package com.pianogame.app.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Set;
import org.junit.Test;

public final class BundledAssetsTest {

    private static final Set<String> ALLOWED_FILES = Set.of(
        "index.html",
        "App Startup and Navigation/bootstrap.js",
        "Play/Game Modes/Traditional (Sideways Notes)/controller.js",
        "Play/Game Modes/Modern (Falling Notes)/controller.js"
    );





    @Test
    public void opensTheHomePageAndFoldersWithSpaces() {
        assertEquals(
            "index.html",
            BundledAssets.assetPathFromUrl(BundledAssets.HOME_URL, ALLOWED_FILES)
        );
        assertEquals(
            "App Startup and Navigation/bootstrap.js",
            BundledAssets.assetPathFromUrl(
                BundledAssets.ROOT + "App%20Startup%20and%20Navigation/bootstrap.js",
                ALLOWED_FILES
            )
        );
    }





    @Test
    public void opensBothGameModeFoldersWithParentheses() {
        assertEquals(
            "Play/Game Modes/Traditional (Sideways Notes)/controller.js",
            BundledAssets.assetPathFromUrl(
                BundledAssets.ROOT +
                    "Play/Game%20Modes/Traditional%20%28Sideways%20Notes%29/controller.js",
                ALLOWED_FILES
            )
        );
        assertEquals(
            "Play/Game Modes/Modern (Falling Notes)/controller.js",
            BundledAssets.assetPathFromUrl(
                BundledAssets.ROOT + "Play/Game%20Modes/Modern%20(Falling%20Notes)/controller.js",
                ALLOWED_FILES
            )
        );
    }





    @Test
    public void blocksUnregisteredFilesAndOutsideLocations() {
        for (String url : new String[] {
            BundledAssets.ROOT + "unregistered.js",
            BundledAssets.ROOT + "%2E%2E/index.html",
            BundledAssets.ROOT + "App%20Startup%20and%20Navigation/../index.html",
            "https://example.com/game/index.html",
            "https://appassets.androidplatform.net/other/index.html"
        }) {
            assertNull(url, BundledAssets.assetPathFromUrl(url, ALLOWED_FILES));
        }
    }





    @Test
    public void blocksInvalidPathsQueriesAndFragments() {
        for (String url : new String[] {
            null,
            BundledAssets.ROOT + "%ZZ/index.html",
            BundledAssets.ROOT + "App Startup and Navigation/bootstrap.js",
            BundledAssets.HOME_URL + "?another-file.js",
            BundledAssets.HOME_URL + "#another-file.js"
        }) {
            assertNull(url, BundledAssets.assetPathFromUrl(url, ALLOWED_FILES));
        }
    }
}
