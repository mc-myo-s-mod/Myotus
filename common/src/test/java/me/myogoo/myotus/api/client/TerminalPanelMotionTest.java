package me.myogoo.myotus.api.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TerminalPanelMotionTest {
    private static final long MS = 1_000_000L;
    private final TerminalPanelMotion motion = new TerminalPanelMotion();

    @Test
    void followIsBoundedAndIndependentOfFrameCount() {
        motion.dragBy(100, -80, 0);
        assertEquals(-5, motion.offsetX(0));
        assertEquals(5, motion.offsetY(0));
        for (int i = 0; i < 4; i++) {
            assertEquals(-0.625f, motion.offsetX(20 * MS));
            assertEquals(0.625f, motion.offsetY(20 * MS));
        }
        assertEquals(0f, motion.offsetX(40 * MS), 0f);
        assertEquals(0f, motion.offsetY(100 * MS), 0f);
    }

    @Test
    void reversingDirectionStartsAtTheCurrentVisualPosition() {
        motion.dragBy(4, -2, 0);
        float before = 4 + motion.offsetX(20 * MS);
        motion.dragBy(-2, 0, 20 * MS);
        assertEquals(before, 2 + motion.offsetX(20 * MS));
        motion.dragBy(0, 0, 30 * MS);
        assertEquals(0, motion.offsetX(60 * MS));
        motion.dragBy(10, -10, 70 * MS);
        motion.reset();
        assertEquals(0, motion.offsetX(70 * MS));
        assertEquals(0, motion.offsetY(70 * MS));
    }

    @Test
    void distantDropHintsFadeBetweenValidEdgesOnly() {
        assertEquals(1, motion.preview(20, 30, 0));
        assertEquals(1, motion.preview(20, 31, MS));
        assertEquals(0, motion.preview(240, 31, 2 * MS));
        assertEquals(20, motion.previousX());
        assertEquals(31, motion.previousY());
        assertEquals(0.5f, motion.preview(240, 32, 42 * MS));
        assertEquals(0x5563c5ff, TerminalPanelMotion.previewColor(0xaa, 0.5f));
        assertEquals(1, motion.preview(240, 32, 82 * MS));
        motion.clearPreview();
        assertEquals(1, motion.preview(20, 30, 83 * MS));
    }
}
