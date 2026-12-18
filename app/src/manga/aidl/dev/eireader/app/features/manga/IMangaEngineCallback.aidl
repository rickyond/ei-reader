package dev.eireader.app.features.manga;

import dev.eireader.app.features.manga.MangaUnitParcel;
import dev.eireader.app.features.manga.MangaPageResult;

/** Engine → app callbacks. oneway so a slow provider never blocks the engine binder thread. */
oneway interface IMangaEngineCallback {
    void onTranslate(String requestId, in List<MangaUnitParcel> units, String bookUrl);
    void onPageDone(in MangaPageResult result);
}
