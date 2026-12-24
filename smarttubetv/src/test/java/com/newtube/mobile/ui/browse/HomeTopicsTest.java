package com.newtube.mobile.ui.browse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** NEWTUBE(topics): the user's own topics - what is kept of the typed text, and their section ids. */
public class HomeTopicsTest {
    @Test
    public void aTopicIsOneLineWithoutStraySpaces() {
        assertEquals("Jazz piano", HomeTopics.clean("  Jazz \n piano "));
        assertEquals("", HomeTopics.clean(" \n "));
    }

    @Test
    public void idsAreStableAndClearOfTheStockSections() {
        assertEquals(HomeTopics.ownId("Jazz"), HomeTopics.ownId("Jazz"));
        assertNotEquals(HomeTopics.ownId("Jazz"), HomeTopics.ownId("Blues"));
        for (String topic : new String[] {"", "Jazz", "料理", "polygenelubricants"}) { // the last hashes to MIN_VALUE
            assertTrue(HomeTopics.ownId(topic) >= 1000);
        }
    }
}
