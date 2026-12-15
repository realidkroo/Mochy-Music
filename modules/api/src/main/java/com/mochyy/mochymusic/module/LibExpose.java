package com.mochyy.mochymusic.module;

/** Optional pack API. The user chooses each playlist and grants edit access separately. */
public final class LibExpose {
    private LibExpose() {}

    /** Implement alongside MochyModule. Called on a worker when startup sync is enabled. */
    public interface Provider {
        void onAppStart();
    }

    /** Available on the ModuleHost passed to attach. Calls block, so use a worker thread. */
    public interface Host {
        String playlists(String request);
    }

    public static final String UNAVAILABLE = "{\"error\":\"unavailable\"}";
}
