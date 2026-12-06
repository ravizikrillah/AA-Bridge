package dev.caraalink.link

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarKeyDispatcherTest {

    @Test
    fun `maps EasyConnection media next and previous codes`() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, CarKeyDispatcher.mapKeyCode(1045))
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, CarKeyDispatcher.mapKeyCode(1048))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, CarKeyDispatcher.mapKeyCode(1046))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, CarKeyDispatcher.mapKeyCode(1049))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, CarKeyDispatcher.mapKeyCode(1047))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, CarKeyDispatcher.mapKeyCode(1050))
    }

    @Test
    fun `maps standard Android media and steering wheel alias keycodes`() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_MEDIA_REWIND))
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_CHANNEL_UP))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, CarKeyDispatcher.mapKeyCode(KeyEvent.KEYCODE_CHANNEL_DOWN))
    }

    @Test
    fun `returns null for unmapped keycodes`() {
        assertNull(CarKeyDispatcher.mapKeyCode(9999))
    }
}
