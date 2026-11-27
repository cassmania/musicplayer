use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ObsidianManifest {
    pub id: String,
    pub name: String,
    pub version: String,
    pub min_app_version: String,
    pub bundle_version: Option<String>,
    pub description: String,
    pub author: String,
    pub is_desktop_only: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionEntry {
    pub min_app_version: String,
    pub bundle_version: String,
    pub release_notes: String,
    pub bundle_tag: String,
}

pub fn parse_semver(version: &str) -> (u32, u32, u32) {
    let mut parts = version.trim_start_matches('v').split('.');
    let major = parts.next().and_then(|s| s.parse().ok()).unwrap_or(0);
    let minor = parts.next().and_then(|s| s.parse().ok()).unwrap_or(0);
    let patch = parts.next().and_then(|s| s.parse().ok()).unwrap_or(0);
    (major, minor, patch)
}

pub fn is_compatible_bundle(manifest_json: &str, versions_json: &str, app_version: &str) -> Result<bool, String> {
    let manifest: ObsidianManifest =
        serde_json::from_str(manifest_json).map_err(|e| format!("Invalid manifest.json: {e}"))?;
    let _versions: HashMap<String, VersionEntry> =
        serde_json::from_str(versions_json).map_err(|e| format!("Invalid versions.json: {e}"))?;
    Ok(parse_semver(app_version) >= parse_semver(&manifest.min_app_version))
}
