package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Selects initial or fallback bounds in the same logical GUI coordinate space as the context.
 * A strategy may size a panel to fit. Return empty when the panel cannot be placed.
 */
@FunctionalInterface
public interface PanelPlacement {
    Optional<PanelRect> place(Context context);

    /** Size a manually positioned panel without the automatic placement margins. */
    default Optional<PanelRect> restore(Context context, int x, int y) {
        return place(context).filter(r -> (long) x + r.width() <= context.viewport().right()
                && (long) y + r.height() <= context.viewport().bottom()).map(r -> r.at(x, y));
    }

    /** Selects a fixed-size panel, using a 2 px viewport margin, host gap and obstacle gap. */
    static PanelPlacement fixed(int width, int height) {
        var fit = new Fit(width, height, 0);
        return greedy(2, 2, 2, space -> Optional.of(fit));
    }

    /**
     * Invokes the caller's size-and-score policy for each free rectangle. Higher scores win;
     * ties prefer left, right, top, bottom in that order, then the smallest displacement from
     * the host-aligned position, then topmost and leftmost. Sizes that do not fit are ignored.
     */
    static PanelPlacement greedy(int margin, int hostGap, int obstacleGap,
            Function<PanelRect, Optional<Fit>> sizing) {
        checkGaps(margin, hostGap, obstacleGap);
        Objects.requireNonNull(sizing, "sizing");
        return new PanelPlacement() {
            @Override
            public Optional<PanelRect> place(Context context) {
                PlacementCandidate best = null;
                for (PanelRect space : context.freeSpaces(margin, hostGap, obstacleGap)) {
                    var fit = sizing.apply(space).orElse(null);
                    if (fit == null || fit.width() > space.width() || fit.height() > space.height()) {
                        continue;
                    }
                    PlacementCandidate candidate = align(space, context.host(), hostGap, fit);
                    if (candidate.preferredOver(best)) {
                        best = candidate;
                    }
                }
                return best != null ? Optional.of(best.bounds()) : Optional.empty();
            }

            @Override
            public Optional<PanelRect> restore(Context context, int x, int y) {
                Fit best = null;
                var spaces = context.allowOverlap() ? List.of(context.viewport()) : context.freeSpaces(0, 0, 0);
                for (var area : spaces) {
                    if (!area.contains(x, y)) continue;
                    var space = new PanelRect(x, y, area.right() - x, area.bottom() - y);
                    var fit = sizing.apply(space).orElse(null);
                    if (fit != null && fit.width() <= space.width() && fit.height() <= space.height()
                            && (best == null || fit.score() > best.score())) best = fit;
                }
                return best == null ? Optional.empty() : Optional.of(new PanelRect(x, y, best.width(), best.height()));
            }
        };
    }

    /** The dimensions chosen for one free rectangle, and a policy-specific score (e.g. visible slots). */
    record Fit(int width, int height, long score) {
        public Fit {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("Panel dimensions must be positive");
            }
        }
    }

    /** Current viewport, host GUI, and additional occupied rectangles such as tabs and outlying slots. */
    record Context(PanelRect viewport, PanelRect host, List<PanelRect> obstacles, boolean allowOverlap) {
        public Context(PanelRect viewport, PanelRect host, List<PanelRect> obstacles) {
            this(viewport, host, obstacles, false);
        }

        public Context {
            Objects.requireNonNull(viewport, "viewport");
            Objects.requireNonNull(host, "host");
            obstacles = List.copyOf(obstacles);
        }

        /** Validates a final position without automatic-placement gaps, allowing edge-to-edge snaps. */
        public boolean fits(PanelRect bounds) {
            if (isEmpty(bounds) || !viewport.contains(bounds)) return false;
            if (allowOverlap) return true;
            if (host.intersects(bounds)) {
                return false;
            }
            return obstacles.stream().noneMatch(bounds::intersects);
        }

        /**
         * Finds maximal free rectangles by subtracting the host and obstacles from the inset viewport.
         * The viable rectangles may overlap each other; their union covers all remaining space.
         */
        public List<PanelRect> freeSpaces(int margin, int hostGap, int obstacleGap) {
            checkGaps(margin, hostGap, obstacleGap);
            if (2L * margin >= viewport.width() || 2L * margin >= viewport.height()) {
                return List.of();
            }
            List<PanelRect> open = List.of(viewport.padded(-margin));
            if (!isEmpty(host)) {
                open = subtract(open, host.padded(hostGap));
            }
            for (PanelRect obstacle : obstacles) {
                if (open.isEmpty()) {
                    break;
                }
                if (!isEmpty(obstacle)) {
                    open = subtract(open, obstacle.padded(obstacleGap));
                }
            }
            return List.copyOf(open);
        }
    }

    private static void checkGaps(int margin, int hostGap, int obstacleGap) {
        if (margin < 0 || hostGap < 0 || obstacleGap < 0) {
            throw new IllegalArgumentException("Placement margins and gaps must be nonnegative");
        }
    }

    private static boolean isEmpty(PanelRect rectangle) {
        return rectangle.width() == 0 || rectangle.height() == 0;
    }

    private static List<PanelRect> subtract(List<PanelRect> open, PanelRect occupied) {
        var next = new ArrayList<PanelRect>();
        for (PanelRect space : open) {
            if (!space.intersects(occupied)) {
                add(next, space);
                continue;
            }
            // Keep the full length of each free strip. Disjoint partitions can hide valid fits.
            if (space.x() < occupied.x()) {
                add(next, new PanelRect(space.x(), space.y(), occupied.x() - space.x(), space.height()));
            }
            if (space.right() > occupied.right()) {
                add(next, new PanelRect(occupied.right(), space.y(), space.right() - occupied.right(), space.height()));
            }
            if (space.y() < occupied.y()) {
                add(next, new PanelRect(space.x(), space.y(), space.width(), occupied.y() - space.y()));
            }
            if (space.bottom() > occupied.bottom()) {
                add(next, new PanelRect(space.x(), occupied.bottom(), space.width(), space.bottom() - occupied.bottom()));
            }
        }
        return next;
    }

    private static void add(List<PanelRect> open, PanelRect rectangle) {
        for (PanelRect existing : open) {
            if (existing.contains(rectangle)) {
                return;
            }
        }
        open.removeIf(rectangle::contains);
        open.add(rectangle);
    }

    private static PlacementCandidate align(PanelRect space, PanelRect host, int gap, Fit fit) {
        int side;
        long preferredX = host.x();
        long preferredY = host.y();
        if (space.right() <= host.x()) {
            side = 0;
            preferredX -= (long) fit.width() + gap;
        } else if (space.x() >= host.right()) {
            side = 1;
            preferredX = (long) host.right() + gap;
        } else if (space.bottom() <= host.y()) {
            side = 2;
            preferredY -= (long) fit.height() + gap;
        } else {
            side = 3;
            preferredY = (long) host.bottom() + gap;
        }
        int x = clamp(preferredX, space.x(), space.right() - fit.width());
        int y = clamp(preferredY, space.y(), space.bottom() - fit.height());
        return new PlacementCandidate(new PanelRect(x, y, fit.width(), fit.height()), fit.score(), side,
                Math.abs(preferredX - x) + Math.abs(preferredY - y));
    }

    private static int clamp(long value, int low, int high) {
        return (int) Math.min(Math.max(value, low), high);
    }
}

record PlacementCandidate(PanelRect bounds, long score, int side, long displacement) {
    boolean preferredOver(PlacementCandidate other) {
        if (other == null) return true;
        if (score != other.score) return score > other.score;
        if (side != other.side) return side < other.side;
        if (displacement != other.displacement) return displacement < other.displacement;
        if (bounds.y() != other.bounds.y()) return bounds.y() < other.bounds.y();
        return bounds.x() < other.bounds.x();
    }
}
