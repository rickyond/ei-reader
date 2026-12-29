package dev.eireader.app.features.settings.data

// What the trailing slot of one Settings > Data bucket row should show.
enum class StorageRowStatus {
    /** 0 B: no Clear action, just a muted "Empty" label. */
    Empty,

    /** Bytes exist and [StorageUsage.isClearable] says Clear can free them. */
    Clearable,

    /** Bytes exist but belong to library/imported content that Clear never touches. */
    Kept,
}

// What the whole Data screen should render. [Loading] covers both the initial
// fetch and any state where no usage has ever arrived, so rows never show fake
// 0 B values.
enum class DataLoadState { Loading, Ready, Unavailable }

// Pure load-state mapping so the screen contract is tested without Compose.
fun dataLoadState(loading: Boolean, hasUsage: Boolean, loadFailed: Boolean): DataLoadState = when {
    loading -> DataLoadState.Loading
    hasUsage -> DataLoadState.Ready
    loadFailed -> DataLoadState.Unavailable
    else -> DataLoadState.Loading
}

// Pure so the row semantics are tested on the JVM without Compose.
fun storageRowStatus(sizeBytes: Long, clearable: Boolean): StorageRowStatus = when {
    sizeBytes <= 0L -> StorageRowStatus.Empty
    clearable -> StorageRowStatus.Clearable
    else -> StorageRowStatus.Kept
}
