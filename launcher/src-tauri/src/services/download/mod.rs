//! Download engine foundation: validated requests, SHA verification,
//! retry/atomic commit and progress callbacks.

pub mod manager;
pub mod task;
pub mod verifier;

pub use manager::DownloadManager;
pub use task::{DownloadRequest, DownloadSnapshot, DownloadState};
