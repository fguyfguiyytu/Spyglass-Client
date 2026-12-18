package com.spyglass.client.notification;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class NotificationManagerTest {
    @Test
    public void postsDeduplicatesAndAutoExpiresWithDeltaTime() {
        NotificationManager manager = new NotificationManager(() -> 0L);
        manager.configure(true, NotificationPosition.TOP_RIGHT, 1000L, 0.2F, 4, true, 0.9F, false);

        long first = manager.post(NotificationType.SUCCESS, "Configuration", "Preset loaded");
        assertTrue(first > 0L);
        assertEquals(-1L, manager.post(NotificationType.SUCCESS, "Configuration", "Preset loaded"));
        assertEquals(1, manager.getActiveCount());
        // Different type or message is not a duplicate.
        assertTrue(manager.post(NotificationType.ERROR, "Configuration", "Preset loaded") > 0L);
        assertEquals(2, manager.getActiveCount());

        for (int i = 0; i < 26; i++) {
            manager.tick(0.05F);
        }
        // 1 second visible + 0.2s exit animation has elapsed.
        assertEquals(0, manager.getActiveCount());
    }

    @Test
    public void stacksRespectMaximumAndExitingItemsFadeOut() {
        NotificationManager manager = new NotificationManager(() -> 0L);
        manager.configure(true, NotificationPosition.BOTTOM_LEFT, 500L, 0.1F, 2, true, 0.8F, false);
        for (int i = 0; i < 5; i++) {
            manager.post(NotificationType.INFO, "Module", "Event " + i);
        }
        List<Notification> active = manager.getActive();
        assertEquals(5, active.size());
        int visible = 0;
        int exiting = 0;
        for (Notification notification : active) {
            if (notification.isExiting()) {
                exiting++;
            } else {
                visible++;
            }
        }
        assertEquals(2, visible);
        assertEquals(3, exiting);
        // Oldest queue entries with no visible fade yet are dropped on the next frame.
        manager.tick(0.01F);
        assertEquals(2, manager.getActiveCount());
        for (int i = 0; i < 15; i++) {
            manager.tick(0.05F);
        }
        assertEquals(0, manager.getActiveCount());
    }

    @Test
    public void disabledManagerDropsPostsAndCanClearActiveNotifications() {
        NotificationManager manager = new NotificationManager(() -> 0L);
        manager.post(NotificationType.WARNING, "HUD", "Check layout");
        manager.configure(false, NotificationPosition.TOP_LEFT, 3000L, 0.18F, 4, true, 0.95F, false);
        assertEquals(0, manager.getActiveCount());
        assertEquals(-1L, manager.post(NotificationType.INFO, "Module", "Ignored"));
        manager.configure(true, NotificationPosition.TOP_LEFT, 3000L, 0.18F, 4, false, 0.5F, true);
        assertTrue(manager.isEnabled());
        assertTrue(manager.isSound());
        assertFalse(manager.isBackground());
        assertNotNull(NotificationPosition.fromLabel("bottom right"));
        assertEquals(NotificationPosition.BOTTOM_RIGHT, NotificationPosition.fromLabel("bottom right"));
        assertEquals(NotificationPosition.TOP_RIGHT, NotificationPosition.fromLabel("unknown"));
    }

    @Test
    public void soundRequestOnlyConsumedWhenEnabledAndSanitisesText() {
        NotificationManager manager = new NotificationManager(() -> 0L);
        manager.configure(true, NotificationPosition.TOP_RIGHT, 3000L, 0.18F, 4, true, 0.95F, false);
        manager.post(NotificationType.INFO, "Title", "First");
        assertFalse(manager.consumeSoundRequest());

        manager.configure(true, NotificationPosition.TOP_RIGHT, 3000L, 0.18F, 4, true, 0.95F, true);
        manager.post(NotificationType.INFO, "  Title\u0000  ", " Message\n ");
        Notification notification = manager.getActive().get(1);
        assertEquals("Title", notification.getTitle());
        assertEquals("Message", notification.getMessage());
        assertTrue(manager.consumeSoundRequest());
        assertFalse(manager.consumeSoundRequest());
        // Empty title falls back, null message is allowed as title-only toast.
        manager.post(NotificationType.INFO, "   ", null);
        assertEquals("Spyglass", manager.getActive().get(2).getTitle());
    }
}
