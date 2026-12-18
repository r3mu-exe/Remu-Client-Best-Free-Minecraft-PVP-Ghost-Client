package dev.renderbridge.gui.kit;

/**
 * The hover cue's edge detector for every target the kit's controls do not own.
 *
 * <p>{@link Control#updateHover} covers the controls a page builds out of the kit. The pages
 * themselves - the sidebar's category rows, the module grid, the top bar's search button - track
 * their own hover state (a {@link Transition} per row) and had <b>no cue at all</b>, which is the
 * "hover sounds new gui me work nahi karre" report: the panels screen plays its own hover sound on
 * its own edges, so the old layout answered the pointer while the sidebar was silent on exactly the
 * rows the user hovers most.
 *
 * <p>One instance per group of targets. Feed it the target under the pointer once per frame
 * ({@code null} when there is none) and it answers {@code true} exactly on the arrival edge - never
 * while the pointer rests on the same target, and again after it has left and come back. Feed it
 * <b>once</b> per frame, from the page's own single hit test: a caller that offers every row in turn
 * would clear the token on the row after the hovered one and cue again next frame.
 *
 * <p>Pure - no input, no game, no sound - so the edge behaviour can be pinned headlessly.
 */
public final class HoverCue {
    /** Where the pointer was on the previous frame. */
    private Object current;

    /**
     * Offers this frame's hovered target.
     *
     * @param token the target under the pointer, or {@code null} when there is none
     * @return true on the frame the pointer <b>arrived</b> on a target
     */
    public boolean update(Object token) {
        if (token == current) return false;
        current = token;
        return token != null;
    }

    /** Forgets where the pointer was - a modal froze the page it was on. */
    public void reset() {
        current = null;
    }
}
