package me.myogoo.myotus.api.client;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** One movement state machine for both screen-space panels and dialog-relative AE2 widgets. */
final class PanelMovement {
    record Pos(int x, int y) {}

    private static final long MOVE_DURATION_NANOS = 160_000_000L;
    private static final int SNAP_DISTANCE = 6;
    final BooleanSupplier animateMovement;
    private final BooleanSupplier snapMovement;
    final LongSupplier nanoTime;
    final TerminalPanelMotion motion = new TerminalPanelMotion();
    int x;
    int y;
    private int width;
    private int height;
    private Pos draggedPosition;
    private Pos dragOffset;
    private Pos dragStartPosition;
    private PanelRect dragExclusionBounds;
    private boolean movedDuringDrag;
    private Pos lastValidDragPosition;
    Pos dropPreviewPosition;
    int snappedEdgeX;
    int snappedEdgeY;
    private Pos animationStart;
    private Pos animationTarget;
    private long animationStartedAt;
    private PanelRect movementBounds;
    private List<PanelRect> snapTargets = List.of();
    private Predicate<PanelRect> canPlace = bounds -> true;
    boolean visible = true;
    boolean handleHighlightEnabled = true;

    boolean shouldHighlightHandle(boolean hovered) {
        return handleHighlightEnabled && (hovered || isDragging());
    }

    PanelMovement(int width, int height, BooleanSupplier animateMovement, LongSupplier nanoTime,
            BooleanSupplier snapMovement) {
        size(width, height);
        this.animateMovement = Objects.requireNonNull(animateMovement);
        this.nanoTime = Objects.requireNonNull(nanoTime);
        this.snapMovement = Objects.requireNonNull(snapMovement);
    }

    void size(int width, int height) {
        this.width = width;
        this.height = height;
    }

    PanelRect bounds() {
        return new PanelRect(x, y, width, height);
    }

    PanelRect exclusion() {
        return dragExclusionBounds != null && (isDragging() || isMoving()) ? dragExclusionBounds : bounds();
    }

    void cancel() {
        if (isDragging()) {
            x = dragStartPosition.x;
            y = dragStartPosition.y;
        }
        dragOffset = null;
        animationTarget = null;
        dropPreviewPosition = null;
        dragExclusionBounds = null;
        snappedEdgeX = snappedEdgeY = 0;
        motion.reset();
    }

    void restore(Pos preferred) {
        if (!isDragging()) draggedPosition = preferred;
    }

    void update() {
        updateMovement();
        if (!isDragging() && !isMoving()) dragExclusionBounds = null;
    }

    void setPosition(Pos position) {
        if (draggedPosition != null) {
            position = clamp(draggedPosition);
        }
        settlePosition(position);
    }

    // AE2 can lay widgets out again during a drag. Only a different destination cancels the movement.
    private void settlePosition(Pos position) {
        if (animationTarget == null || animationTarget.x() != position.x()
                || animationTarget.y() != position.y()) {
            animationTarget = null;
            x = position.x();
            y = position.y();
        }
    }

    boolean isMoving() {
        return animationTarget != null;
    }

    boolean isDragging() { return dragOffset != null; }

    // Settling the lift must not block clicks or extend the recipe viewer exclusion freeze.
    boolean animateFrame() {
        if (!isDragging() && !isMoving() && !motion.isSettling()) return false;
        if (animateMovement.getAsBoolean()) return true;
        motion.reset();
        return false;
    }

    private static int clamp(int value, int low, int high) {
        return Math.max(low, Math.min(high, value));
    }

    private void updateMovement() {
        if (animationTarget == null) {
            return;
        }
        double progress = animateMovement.getAsBoolean()
                ? Math.max(0, Math.min(1, (nanoTime.getAsLong() - animationStartedAt) / (double) MOVE_DURATION_NANOS))
                : 1;
        double eased = TerminalPanelMotion.ease(progress);
        x = (int) Math.round(animationStart.x() + (animationTarget.x() - animationStart.x()) * eased);
        y = (int) Math.round(animationStart.y() + (animationTarget.y() - animationStart.y()) * eased);
        if (progress >= 1) {
            animationTarget = null;
        }
    }

    /** Keep the user's preferred position intact when the viewport needs a temporary fallback. */
    void layout(Pos defaultPosition, PanelRect movementBounds, Predicate<PanelRect> canPlace) {
        boolean boundsChanged = this.movementBounds != null && !this.movementBounds.equals(movementBounds);
        if (isDragging()) {
            this.movementBounds = movementBounds;
            this.canPlace = canPlace;
            if (boundsChanged) {
                motion.reset();
                dragExclusionBounds = null;
                Pos current = clamp(new Pos(x, y));
                x = current.x();
                y = current.y();
            }
            Pos current = new Pos(x, y);
            if (canPlace(current)) {
                dropPreviewPosition = null;
                lastValidDragPosition = current;
            } else {
                Pos candidateDrop = resolveDropPosition(current);
                if (!canPlace(candidateDrop)) candidateDrop = fallbackPosition(defaultPosition, movementBounds);
                if (candidateDrop == null) {
                    dragOffset = null;
                    dropPreviewPosition = null;
                    animationTarget = null;
                    dragExclusionBounds = null;
                    snappedEdgeX = snappedEdgeY = 0;
                    movedDuringDrag = false;
                    visible = false;
                    return;
                }
                dropPreviewPosition = candidateDrop;
                if (lastValidDragPosition == null || !canPlace(clamp(lastValidDragPosition))) {
                    lastValidDragPosition = candidateDrop;
                }
            }
            visible = true;
            return;
        }
        if (boundsChanged) {
            motion.reset();
            animationTarget = null;
            dragExclusionBounds = null;
        }
        this.movementBounds = movementBounds;
        this.canPlace = canPlace;
        Pos position = clamp(draggedPosition != null ? draggedPosition : defaultPosition);
        if (!canPlace(position)) {
            position = fallbackPosition(defaultPosition, movementBounds);
            // Do not overlap the terminal: an impossibly small window must be enlarged to reveal the panel.
            visible = position != null;
            if (!visible) {
                dragOffset = null;
                animationTarget = null;
                return;
            }
        }
        visible = true;
        settlePosition(position);
    }

    private Pos fallbackPosition(Pos defaultPosition, PanelRect movementBounds) {
        return java.util.stream.Stream.of(defaultPosition, new Pos(x, y),
                        new Pos(movementBounds.x(), movementBounds.y()),
                        new Pos(movementBounds.x() + movementBounds.width(), movementBounds.y()),
                        new Pos(movementBounds.x(), movementBounds.y() + movementBounds.height()),
                        new Pos(movementBounds.x() + movementBounds.width(),
                                movementBounds.y() + movementBounds.height()))
                .map(this::clamp).filter(this::canPlace).findFirst().orElse(null);
    }

    private boolean canPlace(Pos position) {
        PanelRect candidate = new PanelRect(position.x(), position.y(), width, height);
        return (movementBounds == null || movementBounds.contains(candidate)) && canPlace.test(candidate);
    }

    /** Dialog-relative edges, refreshed after all module panels have been laid out. Excludes this panel. */
    void setSnapTargets(List<PanelRect> targets) {
        snapTargets = List.copyOf(targets);
    }

    private Pos snapPosition(Pos raw) {
        clearSnapAxes(raw);
        if (snapTargets.isEmpty() || !snapMovement.getAsBoolean()) {
            return raw;
        }
        var xs = new LinkedHashSet<Integer>();
        var ys = new LinkedHashSet<Integer>();
        for (PanelRect target : snapTargets) {
            if (target.width() <= 0 || target.height() <= 0) {
                continue;
            }
            int right = target.x() + target.width();
            int bottom = target.y() + target.height();
            if (raw.y() + height + SNAP_DISTANCE >= target.y() && raw.y() <= bottom + SNAP_DISTANCE) {
                for (int edge : new int[] {target.x() - width, right, target.x(), right - width}) {
                    if (Math.abs(edge - raw.x()) <= SNAP_DISTANCE) {
                        xs.add(edge);
                    }
                }
            }
            if (raw.x() + width + SNAP_DISTANCE >= target.x() && raw.x() <= right + SNAP_DISTANCE) {
                for (int edge : new int[] {target.y() - height, bottom, target.y(), bottom - height}) {
                    if (Math.abs(edge - raw.y()) <= SNAP_DISTANCE) {
                        ys.add(edge);
                    }
                }
            }
        }
        // An edge that is already aligned must beat a nearby alternative, not count as "unsnapped".
        boolean alignedX = xs.contains(raw.x());
        boolean alignedY = ys.contains(raw.y());
        xs.add(raw.x());
        ys.add(raw.y());
        Pos best = raw;
        int bestAxes = 0;
        int bestDistance = Integer.MAX_VALUE;
        for (int snapX : xs) {
            for (int snapY : ys) {
                int axes = (snapX != raw.x() || alignedX ? 1 : 0)
                        + (snapY != raw.y() || alignedY ? 1 : 0);
                int distance = Math.abs(snapX - raw.x()) + Math.abs(snapY - raw.y());
                if (axes == 0 || axes < bestAxes || axes == bestAxes && distance >= bestDistance) {
                    continue;
                }
                Pos candidate = new Pos(snapX, snapY);
                if (!canPlace(candidate) || snapTargets.stream().anyMatch(target -> target.width() > 0
                        && target.height() > 0 && snapX < target.x() + target.width()
                        && snapX + width > target.x() && snapY < target.y() + target.height()
                        && snapY + height > target.y())) {
                    continue;
                }
                best = candidate;
                bestAxes = axes;
                bestDistance = distance;
            }
        }
        if (bestAxes > 0) {
            for (PanelRect target : snapTargets) {
                int right = target.x() + target.width(), bottom = target.y() + target.height();
                if (best.x() != raw.x() || alignedX) {
                    if (best.x() == target.x() - width || best.x() == right - width) snappedEdgeX = 1;
                    else if (best.x() == right || best.x() == target.x()) snappedEdgeX = -1;
                }
                if (best.y() != raw.y() || alignedY) {
                    if (best.y() == target.y() - height || best.y() == bottom - height) snappedEdgeY = 1;
                    else if (best.y() == bottom || best.y() == target.y()) snappedEdgeY = -1;
                }
            }
        }
        return best;
    }

    private Pos clearSnapAxes(Pos raw) {
        snappedEdgeX = snappedEdgeY = 0;
        return raw;
    }

    private Pos resolveDropPosition(Pos raw) {
        Pos fallback = clamp(lastValidDragPosition != null ? lastValidDragPosition : new Pos(x, y));
        Pos best = canPlace(fallback) ? fallback : clamp(new Pos(x, y));
        int distance = canPlace(best) ? Math.abs(best.x() - raw.x()) + Math.abs(best.y() - raw.y())
                : Integer.MAX_VALUE;
        var candidates = new java.util.ArrayList<Pos>();
        candidates.add(new Pos(raw.x(), fallback.y()));
        candidates.add(new Pos(fallback.x(), raw.y()));
        for (PanelRect target : snapTargets) {
            int right = target.x() + target.width(), bottom = target.y() + target.height();
            if (target.width() <= 0 || target.height() <= 0 || raw.x() >= right
                    || raw.x() + width <= target.x() || raw.y() >= bottom
                    || raw.y() + height <= target.y()) continue;
            int[] xs = {raw.x(), target.x() - width, right, target.x(), right - width};
            int[] ys = {raw.y(), target.y() - height, bottom, target.y(), bottom - height};
            for (int cx : xs) for (int cy : ys) candidates.add(new Pos(cx, cy));
        }
        for (Pos candidate : candidates) {
            candidate = clamp(candidate);
            int d = Math.abs(candidate.x() - raw.x()) + Math.abs(candidate.y() - raw.y());
            if (d < distance && canPlace(candidate)) {
                best = candidate;
                distance = d;
            }
        }
        return best;
    }

    private Pos clamp(Pos position) {
        if (movementBounds == null) {
            return position;
        }
        return new Pos(
                clamp(position.x(), movementBounds.x(), Math.max(movementBounds.x(),
                        movementBounds.x() + movementBounds.width() - width)),
                clamp(position.y(), movementBounds.y(), Math.max(movementBounds.y(),
                        movementBounds.y() + movementBounds.height() - height)));
    }

    void begin(Pos mouse) {
        dragOffset = new Pos(mouse.x() - x, mouse.y() - y);
        motion.reset();
        dragStartPosition = new Pos(x, y);
        lastValidDragPosition = new Pos(x, y);
        dragExclusionBounds = bounds();
        movedDuringDrag = false;
        dropPreviewPosition = null;
        snappedEdgeX = snappedEdgeY = 0;
    }

    /** Only a committed, user-initiated change may be persisted. */
    Pos release() {
        if (!isDragging()) return null;
        Pos current = new Pos(x, y);
        Pos finalTarget = dropPreviewPosition != null ? dropPreviewPosition
                : (canPlace(current) ? current : lastValidDragPosition);
        if ((snappedEdgeX != 0 || snappedEdgeY != 0) && dropPreviewPosition == null
                && current.equals(finalTarget) && animateMovement.getAsBoolean()) {
            motion.releaseSnap(nanoTime.getAsLong());
        }
        dragOffset = null;
        dropPreviewPosition = null;
        snappedEdgeX = snappedEdgeY = 0;
        if (finalTarget == null) {
            movedDuringDrag = false;
            dragExclusionBounds = null;
            return null;
        }
        boolean changed = finalTarget.x() != dragStartPosition.x()
                || finalTarget.y() != dragStartPosition.y();
        if (movedDuringDrag || changed) draggedPosition = finalTarget;
        if (finalTarget.x() != x || finalTarget.y() != y) {
            if (animateMovement.getAsBoolean()) {
                animationStart = current;
                animationTarget = finalTarget;
                animationStartedAt = nanoTime.getAsLong();
            } else {
                animationTarget = null;
                x = finalTarget.x();
                y = finalTarget.y();
            }
        }
        return movedDuringDrag && changed ? finalTarget : null;
    }

    void drag(Pos mouse, boolean bypass) {
        if (!isDragging()) return;
        Pos raw = clamp(new Pos(mouse.x() - dragOffset.x(), mouse.y() - dragOffset.y()));
        Pos candidate = bypass ? clearSnapAxes(raw) : snapPosition(raw);
        int oldX = x, oldY = y;
        animationTarget = null;
        if (canPlace(candidate)) {
            x = candidate.x();
            y = candidate.y();
            lastValidDragPosition = candidate;
            draggedPosition = candidate;
            dropPreviewPosition = null;
            movedDuringDrag |= x != dragStartPosition.x() || y != dragStartPosition.y();
        } else {
            x = raw.x();
            y = raw.y();
            snappedEdgeX = snappedEdgeY = 0;
            dropPreviewPosition = resolveDropPosition(raw);
            movedDuringDrag |= dropPreviewPosition.x() != dragStartPosition.x()
                    || dropPreviewPosition.y() != dragStartPosition.y();
        }
        if (dropPreviewPosition == null) motion.clearPreview();
        if (animateMovement.getAsBoolean()) {
            motion.dragBy(x - oldX, y - oldY, nanoTime.getAsLong());
        } else {
            motion.reset();
        }
    }
}
