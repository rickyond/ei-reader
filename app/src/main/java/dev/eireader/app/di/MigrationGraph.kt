package dev.eireader.app.di

import dev.eireader.app.features.migration.data.BookMigrationTargets
import dev.eireader.app.features.migration.data.MigrationSearch
import dev.eireader.data.library.migration.BookMigrationCoordinator

/** One read/write surface for the migration sheet and the full screen. */
class MigrationGraph(
    val coordinator: BookMigrationCoordinator,
    val search: MigrationSearch,
    val targets: BookMigrationTargets,
)
