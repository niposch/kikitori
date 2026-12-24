package com.newtube.mobile.ui.browse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** NEWTUBE(topics): topics that are searches - what is kept of a text, and their section ids. */
public class HomeTopicsTest {
    @Test
    public void aTopicIsOneLineWithoutStraySpaces() {
        assertEquals("Jazz piano", HomeTopics.clean("  Jazz \n piano "));
        assertEquals("", HomeTopics.clean(" \n "));
    }

    @Test
    public void idsAreStableAndClearOfTheStockSections() {
        assertEquals(HomeTopics.searchId("Jazz"), HomeTopics.searchId("Jazz"));
        assertNotEquals(HomeTopics.searchId("Jazz"), HomeTopics.searchId("Blues"));
        for (String topic : new String[] {"", "Jazz", "料理", "polygenelubricants"}) { // the last hashes to MIN_VALUE
            assertTrue(HomeTopics.searchId(topic) >= 1000);
        }
    }
}
