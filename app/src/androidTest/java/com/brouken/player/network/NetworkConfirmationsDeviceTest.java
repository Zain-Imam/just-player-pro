package com.brouken.player.network;

import android.app.UiAutomation;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.brouken.player.R;
import com.brouken.player.SettingsActivity;

import org.junit.Test;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.UUID;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class NetworkConfirmationsDeviceTest {
    @Test
    public void backFromAddAndNestedFolderKeepsNetworkBrowserOpen() throws Exception {
        final String base = InstrumentationRegistry.getArguments().getString("nestedNetworkFixture");
        assumeNotNull(base);
        final android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final Server server = new Server(UUID.randomUUID().toString(), base, "", "", "", "QA Navigation");
        server.save(context);
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> new NetworkBrowser(activity, uri -> {}).show());
            click(ui, context.getString(R.string.network_add));
            awaitText(ui, context.getString(R.string.network_connect));
            back(ui);
            click(ui, server.label());
            click(ui, "Nested");
            awaitText(ui, "film.mp4");
            back(ui);
            click(ui, "Nested");
            awaitText(ui, "film.mp4");
            back(ui);
            back(ui);
            awaitText(ui, context.getString(R.string.network_dlna_discover));
        } finally {
            server.remove(context);
        }
    }

    @Test
    public void saveMoveFavouriteAndRemoveConfirmTheirActions() throws Exception {
        final String base = InstrumentationRegistry.getArguments().getString("fixture");
        assumeNotNull(base);
        final android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final Server first = new Server(UUID.randomUUID().toString(), base, "", "", "", "QA first");
        final Server second = new Server(UUID.randomUUID().toString(), base, "", "", "", "QA second");
        final Favourites item = new Favourites(second.id, Collections.emptyList(),
                new RemoteFiles.Entry("QA film.mp4", false, 100));
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            final NetworkBrowser[] browser = new NetworkBrowser[1];
            screen.onActivity(activity -> {
                browser[0] = new NetworkBrowser(activity, uri -> {});
                browser[0].show();
                invoke(browser[0], "connect", new Class<?>[]{Server.class}, first);
            });
            toast(ui, context.getString(R.string.network_server_saved),
                    () -> click(ui, context.getString(R.string.network_connect)));
            assertTrue(Server.ids(context).contains(first.id));
            second.save(context);
            screen.onActivity(activity -> invoke(browser[0], "reorder", new Class<?>[]{Server.class}, second));
            toast(ui, context.getString(R.string.network_server_moved),
                    () -> click(ui, context.getString(R.string.network_move_up)));
            assertTrue(Server.ids(context).indexOf(second.id) < Server.ids(context).indexOf(first.id));
            for (boolean add : new boolean[]{true, false}) {
                screen.onActivity(activity -> invoke(browser[0], "favouriteMenu",
                        new Class<?>[]{Favourites.class}, item));
                toast(ui, context.getString(add ? R.string.home_pinned : R.string.home_unpinned),
                        () -> click(ui, context.getString(add ? R.string.network_favourite : R.string.network_unfavourite)));
                assertTrue(add == item.contains(context));
            }
            screen.onActivity(activity -> invoke(browser[0], "remove", new Class<?>[]{Server.class}, second));
            toast(ui, context.getString(R.string.network_server_removed),
                    () -> click(ui, context.getString(R.string.delete_confirmation)));
            assertFalse(Server.ids(context).contains(second.id));
        } finally {
            Favourites.removeServer(context, first.id);
            Favourites.removeServer(context, second.id);
            first.remove(context);
            second.remove(context);
        }
    }

    private static void toast(UiAutomation ui, String text, Runnable action) throws Exception {
        final AccessibilityEvent event = ui.executeAndWaitForEvent(action,
                update -> update.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                        && update.getText().stream().anyMatch(message -> text.contentEquals(message)), 12_000);
        event.recycle();
    }

    private static void back(UiAutomation ui) {
        final AccessibilityNodeInfo before = ui.getRootInActiveWindow();
        final int window = before == null ? -1 : before.getWindowId();
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        final long deadline = SystemClock.elapsedRealtime() + 5_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            final AccessibilityNodeInfo after = ui.getRootInActiveWindow();
            if (after != null && after.getWindowId() != window) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Back did not return to the previous window");
    }

    private static void awaitText(UiAutomation ui, String text) {
        final long deadline = SystemClock.elapsedRealtime() + 5_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            final AccessibilityNodeInfo root = ui.getRootInActiveWindow();
            if (root != null && !root.findAccessibilityNodeInfosByText(text).isEmpty()) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Text not found: " + text);
    }

    private static void click(UiAutomation ui, String text) {
        final long deadline = SystemClock.elapsedRealtime() + 5_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            final AccessibilityNodeInfo root = ui.getRootInActiveWindow();
            if (root != null) {
                for (AccessibilityNodeInfo match : root.findAccessibilityNodeInfosByText(text)) {
                    if (match.getText() != null && text.equalsIgnoreCase(match.getText().toString())) {
                        final AccessibilityNodeInfo target = match.isClickable() ? match : match.getParent();
                        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
                    }
                }
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Action not found: " + text);
    }

    private static void invoke(NetworkBrowser browser, String name, Class<?>[] types, Object... args) {
        try {
            final Method method = NetworkBrowser.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(browser, args);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
