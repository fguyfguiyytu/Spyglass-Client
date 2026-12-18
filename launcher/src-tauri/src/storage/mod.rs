//! Persistent storage helpers.
//!
//! `accounts` stores only non-secret account metadata in the launcher's own
//! configuration directory with validated paths and atomic replacement. Token
//! material is stored exclusively in Windows Credential Manager.

pub mod accounts;
pub mod instances;
pub mod settings;
