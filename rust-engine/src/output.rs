//! A single producer (render worker) and a single consumer (AAudio).
//! Only the callback advances read, and only the worker advances write.
use std::sync::atomic::{AtomicU32, AtomicUsize, Ordering};

struct AudioQueue {
    samples: Vec<AtomicU32>,
    read: AtomicUsize,
    write: AtomicUsize,
    shortages: AtomicU32,
}

impl AudioQueue {
    fn new(capacity: usize) -> Self {
        Self {
            samples: (0..capacity.next_power_of_two())
                .map(|_| AtomicU32::new(0))
                .collect(),
            read: AtomicUsize::new(0),
            write: AtomicUsize::new(0),
            shortages: AtomicU32::new(0),
        }
    }

    fn push(&self, input: &[f32], limit: usize) -> bool {
        let write = self.write.load(Ordering::Relaxed);
        let queued = write.wrapping_sub(self.read.load(Ordering::Acquire));
        if queued + input.len() > limit.min(self.samples.len()) {
            return false;
        }
        let mask = self.samples.len() - 1;
        for (i, sample) in input.iter().enumerate() {
            self.samples[write.wrapping_add(i) & mask].store(sample.to_bits(), Ordering::Relaxed);
        }
        self.write
            .store(write.wrapping_add(input.len()), Ordering::Release);
        true
    }

    fn pull(&self, output: &mut [f32]) {
        let read = self.read.load(Ordering::Relaxed);
        let count = self
            .write
            .load(Ordering::Acquire)
            .wrapping_sub(read)
            .min(output.len());
        let mask = self.samples.len() - 1;
        for (i, sample) in output[..count].iter_mut().enumerate() {
            *sample =
                f32::from_bits(self.samples[read.wrapping_add(i) & mask].load(Ordering::Relaxed));
        }
        if count < output.len() {
            output[count..].fill(0.0);
            self.shortages.fetch_add(1, Ordering::Relaxed);
        }
        self.read.store(read.wrapping_add(count), Ordering::Release);
    }
}

#[cfg(target_os = "android")]
pub mod android {
    use super::*;
    use std::cell::RefCell;
    use std::ffi::c_void;
    use std::ptr::null_mut;

    type Handle = *mut c_void;
    type Callback = unsafe extern "C" fn(Handle, Handle, Handle, i32) -> i32;

    #[link(name = "aaudio")]
    extern "C" {
        fn AAudio_createStreamBuilder(builder: *mut Handle) -> i32;
        fn AAudioStreamBuilder_delete(builder: Handle) -> i32;
        fn AAudioStreamBuilder_setFormat(builder: Handle, format: i32);
        fn AAudioStreamBuilder_setSampleRate(builder: Handle, rate: i32);
        fn AAudioStreamBuilder_setChannelCount(builder: Handle, count: i32);
        fn AAudioStreamBuilder_setPerformanceMode(builder: Handle, mode: i32);
        fn AAudioStreamBuilder_setFramesPerDataCallback(builder: Handle, frames: i32);
        fn AAudioStreamBuilder_setDataCallback(builder: Handle, callback: Callback, user: Handle);
        fn AAudioStreamBuilder_openStream(builder: Handle, stream: *mut Handle) -> i32;
        fn AAudioStream_requestStart(stream: Handle) -> i32;
        fn AAudioStream_requestStop(stream: Handle) -> i32;
        fn AAudioStream_close(stream: Handle) -> i32;
        fn AAudioStream_getState(stream: Handle) -> i32;
        fn AAudioStream_getXRunCount(stream: Handle) -> i32;
        fn AAudioStream_getFramesPerBurst(stream: Handle) -> i32;
        fn AAudioStream_setBufferSizeInFrames(stream: Handle, frames: i32) -> i32;
    }

    unsafe extern "C" fn callback(_: Handle, user: Handle, data: Handle, frames: i32) -> i32 {
        // Builder requests interleaved PCM float stereo. The queue's stable
        // allocation lives until close() has joined the callback thread.
        let queue = &*user.cast::<AudioQueue>();
        queue.pull(std::slice::from_raw_parts_mut(
            data.cast::<f32>(),
            frames as usize * 2,
        ));
        0
    }

    pub struct Stream {
        handle: Handle,
        queue: Box<AudioQueue>,
        limit: usize,
    }

    impl Drop for Stream {
        fn drop(&mut self) {
            unsafe {
                AAudioStream_requestStop(self.handle);
                AAudioStream_close(self.handle);
            }
        }
    }

    thread_local! {
        static OUTPUT: RefCell<Option<Stream>> = const { RefCell::new(None) };
    }

    pub fn close() {
        OUTPUT.with(|slot| slot.borrow_mut().take());
    }

    pub fn open(rate: i32, frames: i32) -> bool {
        close();
        if !(128..=512).contains(&frames) {
            return false;
        }
        let limit = frames as usize * 4;
        let queue = Box::new(AudioQueue::new(limit));
        let mut builder = null_mut();
        let mut handle = null_mut();
        unsafe {
            if AAudio_createStreamBuilder(&mut builder) != 0 {
                return false;
            }
            AAudioStreamBuilder_setFormat(builder, 2); // AAUDIO_FORMAT_PCM_FLOAT
            AAudioStreamBuilder_setSampleRate(builder, rate);
            AAudioStreamBuilder_setChannelCount(builder, 2);
            AAudioStreamBuilder_setPerformanceMode(builder, 12); // LOW_LATENCY
            AAudioStreamBuilder_setFramesPerDataCallback(builder, frames);
            AAudioStreamBuilder_setDataCallback(
                builder,
                callback,
                (&*queue as *const AudioQueue).cast_mut().cast(),
            );
            let result = AAudioStreamBuilder_openStream(builder, &mut handle);
            AAudioStreamBuilder_delete(builder);
            if result != 0 {
                return false;
            }
            let stream = Stream {
                handle,
                queue,
                limit,
            };
            let burst = AAudioStream_getFramesPerBurst(handle);
            if burst > 0 {
                AAudioStream_setBufferSizeInFrames(handle, burst * 2);
            }
            stream.queue.push(&vec![0.0; limit / 2], limit);
            if AAudioStream_requestStart(handle) != 0 {
                return false;
            }
            OUTPUT.with(|slot| *slot.borrow_mut() = Some(stream));
        }
        true
    }

    // Negative codes signal a full queue (-1) or failed stream (-2).
    pub fn submit(samples: &[f32]) -> i32 {
        OUTPUT.with(|slot| {
            let slot = slot.borrow();
            let Some(stream) = slot.as_ref() else {
                return -2;
            };
            unsafe {
                if !matches!(AAudioStream_getState(stream.handle), 3 | 4) {
                    return -2;
                }
                if !stream.queue.push(samples, stream.limit) {
                    return -1;
                }
                let xruns = AAudioStream_getXRunCount(stream.handle).max(0);
                xruns.saturating_add(stream.queue.shortages.load(Ordering::Relaxed) as i32)
            }
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn handles_backpressure_wraparound_and_starvation() {
        let queue = AudioQueue::new(8);
        queue.write.store(usize::MAX - 3, Ordering::Relaxed);
        queue.read.store(usize::MAX - 3, Ordering::Relaxed);
        assert!(queue.push(&[1., 2., 3., 4., 5., 6.], 8));
        assert!(!queue.push(&[7., 8., 9., 10.], 8));
        let mut out = [0.; 4];
        queue.pull(&mut out);
        assert_eq!(out, [1., 2., 3., 4.]);
        assert!(queue.push(&[7., 8., 9., 10.], 8));
        let mut out = [1.; 8];
        queue.pull(&mut out);
        assert_eq!(out, [5., 6., 7., 8., 9., 10., 0., 0.]);
        assert_eq!(queue.shortages.load(Ordering::Relaxed), 1);
    }
}
