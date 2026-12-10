package com.aurorastudios.books.client;

/**
 * Implemented by the Scholar edit-screen mixin so the Forge mouse events can
 * drive sidecar illustration dragging without depending on SRG method names
 * that the edit screen doesn't declare.
 */
public interface SidecarDraggable {

    /** Starts dragging the illustration under the cursor; true if one was grabbed. */
    boolean auroraBooks$tryStartDrag(double mouseX, double mouseY, int button);

    /** Moves the dragged illustration; true while a drag is active. */
    boolean auroraBooks$dragTo(double mouseX, double mouseY);

    /** Ends the current drag; true if a drag was active. */
    boolean auroraBooks$endDrag();
}
