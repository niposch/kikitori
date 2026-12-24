package com.newtube.mobile.ui.browse;

import static org.junit.Assert.assertEquals;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** NEWTUBE(topics): which tiles of a shelf are topics, and how they add up over the days. */
public class AccountTopicsTest {
    @Test
    public void onlySearchTilesAreTopics() {
        MediaGroup shelf = shelf(tile("getSearchQuery", "Jazz  piano"), tile("getVideoId", "abc"),
                tile("getChannelId", "UC1"), null, tile("getSearchQuery", " "));
        assertEquals(Collections.singletonList("Jazz piano"), AccountTopics.searchTopics(shelf));
        assertEquals(Collections.emptyList(), AccountTopics.searchTopics(null));
    }

    @Test
    public void newTopicsComeFirstWithoutRepeatsOrRemovedOnes() {
        assertEquals(Arrays.asList("c", "a", "b"),
                AccountTopics.merge(Arrays.asList("c", "a", "x"), Arrays.asList("a", "b", "x"), Collections.singletonList("x")));
    }

    @Test
    public void theOldestTopicsDropOutOfAFullRow() {
        List<String> older = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            older.add("old" + i);
        }
        List<String> merged = AccountTopics.merge(Arrays.asList("new1", "new2"), older, Collections.emptyList());
        assertEquals(12, merged.size());
        assertEquals("new1", merged.get(0));
        assertEquals("old9", merged.get(11));
    }

    private static MediaGroup shelf(MediaItem... tiles) {
        return answering(MediaGroup.class, "getMediaItems", Arrays.asList(tiles));
    }

    private static MediaItem tile(String method, String value) {
        return answering(MediaItem.class, method, value);
    }

    /** An item that knows one thing about itself. */
    private static <T> T answering(Class<T> type, String method, Object value) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, called, args) -> {
            if (called.getName().equals(method)) {
                return value;
            }
            Class<?> result = called.getReturnType();
            return result == boolean.class ? (Object) false : result == int.class ? (Object) 0
                    : result == long.class ? (Object) 0L : result == float.class ? (Object) 0f : null;
        }));
    }
}
