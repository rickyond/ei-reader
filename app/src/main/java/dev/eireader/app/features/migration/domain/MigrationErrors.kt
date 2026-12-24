package dev.eireader.app.features.migration.domain

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R

/**
 * Coordinator failures that have a localized explanation. Everything else is
 * shown as-is (plugin reports already carry their own sanitized text).
 */
enum class MigrationErrorKind {
    OldBookMissing,
    TargetChaptersInvalid,
    TargetBookMissing,
    SameBook,
    TargetCreateFailed,
    OldBookDeleteFailed,
}

fun migrationErrorKind(message: String): MigrationErrorKind? {
    val text = message.trim()
    return when {
        text.startsWith("Old book ") && text.endsWith(" is not in the library") ->
            MigrationErrorKind.OldBookMissing
        text == "Target chapters are empty, blank or duplicated" ->
            MigrationErrorKind.TargetChaptersInvalid
        text.startsWith("Target book ") && text.endsWith(" is not in the library") ->
            MigrationErrorKind.TargetBookMissing
        text == "Source and target book are the same row" ->
            MigrationErrorKind.SameBook
        text == "Cannot create or resolve the target book" ->
            MigrationErrorKind.TargetCreateFailed
        text == "Cannot remove the old book" ->
            MigrationErrorKind.OldBookDeleteFailed
        else -> null
    }
}

@Composable
fun migrationErrorMessage(message: String): String = when (migrationErrorKind(message)) {
    MigrationErrorKind.OldBookMissing -> stringResource(R.string.migration_error_old_missing)
    MigrationErrorKind.TargetChaptersInvalid -> stringResource(R.string.migration_error_target_chapters)
    MigrationErrorKind.TargetBookMissing -> stringResource(R.string.migration_error_target_missing)
    MigrationErrorKind.SameBook -> stringResource(R.string.migration_error_same_book)
    MigrationErrorKind.TargetCreateFailed -> stringResource(R.string.migration_error_target_create)
    MigrationErrorKind.OldBookDeleteFailed -> stringResource(R.string.migration_error_delete_old)
    null -> message.ifBlank { stringResource(R.string.migration_unknown_error) }
}
