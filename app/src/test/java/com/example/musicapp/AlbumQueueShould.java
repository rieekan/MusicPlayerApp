package com.example.musicapp;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class AlbumQueueShould {

    private static final String KEY = AlbumQueue.keyOf("Anton Bruckner", "Anton Bruckner: Symphony No. 8");

    private static AlbumQueue threeTrackQueue() {
        List<File> tracks = Arrays.asList(new File("I.mp3"), new File("II.mp3"), new File("III.mp3"));
        List<String> titles = Arrays.asList("I. Allegro moderato", "II. Scherzo", "III. Adagio");
        return new AlbumQueue(KEY, tracks, titles);
    }

    @Test
    public void startAtTrackOne() {
        AlbumQueue queue = threeTrackQueue();
        assertEquals(0, queue.getIndex());
        assertEquals(new File("I.mp3"), queue.current());
        assertEquals("I. Allegro moderato", queue.currentTitle());
    }

    @Test
    public void playEveryTrackInOrder() {
        AlbumQueue queue = threeTrackQueue();
        assertTrue(queue.advance());
        assertEquals(new File("II.mp3"), queue.current());
        assertTrue(queue.advance());
        assertEquals(new File("III.mp3"), queue.current());
    }

    @Test
    public void stopAfterTheLastTrack() {
        AlbumQueue queue = threeTrackQueue();
        queue.advance();
        queue.advance();
        assertFalse(queue.advance());
        assertNull(queue.current());
        assertNull(queue.currentTitle());
        assertFalse(queue.advance());
    }

    @Test
    public void reportAnEmptyAlbum() {
        AlbumQueue queue = new AlbumQueue(KEY, new ArrayList<File>(), new ArrayList<String>());
        assertTrue(queue.isEmpty());
        assertNull(queue.current());
        assertFalse(queue.advance());
    }

    @Test
    public void fallBackToTheFilenameWhenATitleIsMissing() {
        AlbumQueue queue = new AlbumQueue(KEY, Arrays.asList(new File("I.mp3")), Collections.<String>emptyList());
        assertEquals("I.mp3", queue.currentTitle());
    }

    @Test
    public void matchOnlyItsOwnArtistAndAlbum() {
        AlbumQueue queue = threeTrackQueue();
        assertTrue(queue.isFor(AlbumQueue.keyOf("Anton Bruckner", "Anton Bruckner: Symphony No. 8")));
        assertFalse(queue.isFor(AlbumQueue.keyOf("Other Artist", "Anton Bruckner: Symphony No. 8")));
        assertFalse(queue.isFor(AlbumQueue.keyOf("Anton Bruckner", "Symphony No.4 'Romantic'")));
    }

    @Test
    public void stepBackOneTrack() {
        AlbumQueue queue = threeTrackQueue();
        queue.advance();
        queue.advance();
        assertTrue(queue.previous());
        assertEquals(new File("II.mp3"), queue.current());
    }

    @Test
    public void stayOnTrackOneWhenSteppingBack() {
        AlbumQueue queue = threeTrackQueue();
        assertFalse(queue.previous());
        assertEquals(0, queue.getIndex());
        assertEquals(new File("I.mp3"), queue.current());
    }

    @Test
    public void startFromAnyTrack() {
        AlbumQueue queue = threeTrackQueue();
        assertTrue(queue.jumpTo(2));
        assertEquals(new File("III.mp3"), queue.current());
        assertEquals("III. Adagio", queue.currentTitle());
        assertFalse(queue.advance());
        assertEquals(3, queue.size());
    }

    @Test
    public void ignoreAJumpOutsideTheAlbum() {
        AlbumQueue queue = threeTrackQueue();
        queue.advance();
        assertFalse(queue.jumpTo(3));
        assertFalse(queue.jumpTo(-1));
        assertEquals(1, queue.getIndex());
    }

    @Test
    public void notBeChangedByTheCallersListAfterwards() {
        List<File> tracks = new ArrayList<>(Arrays.asList(new File("I.mp3"), new File("II.mp3")));
        AlbumQueue queue = new AlbumQueue(KEY, tracks, Arrays.asList("I", "II"));
        tracks.clear();
        assertEquals(new File("I.mp3"), queue.current());
        assertTrue(queue.advance());
    }
}
