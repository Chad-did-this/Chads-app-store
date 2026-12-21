package com.sets.minikeyboard2;

final class WisprSkinPlacement {

    static final String PACKAGE = "com.wispr.flowapp";

    static boolean isWispr(CharSequence name) {
        return name != null && PACKAGE.contentEquals(name);
    }

    static final class Box {

        final int left;
        final int top;
        final int right;
        final int bottom;

        Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        int width() {
            return right - left;
        }

        int height() {
            return bottom - top;
        }

        boolean valid() {
            return width() > 0 && height() > 0;
        }

        boolean contains(Box other) {
            return other != null && other.valid() && other.left >= left
                    && other.top >= top && other.right <= right && other.bottom <= bottom;
        }

        boolean intersects(Box other) {
            return other != null && left < other.right && right > other.left
                    && top < other.bottom && bottom > other.top;
        }

        Box expand(int gap) {
            return new Box(left - gap, top - gap, right + gap, bottom + gap);
        }
    }

    static Box automatic(Box screen, Box wispr, int desired, int minimum, int gap) {
        if (screen == null || wispr == null || !screen.valid() || !wispr.valid()
                || desired < minimum || minimum <= 0 || gap < 0) {
            return null;
        }

        Box protectedArea = wispr.expand(gap);
        boolean rightSide = (long) wispr.left + wispr.right >= (long) screen.left + screen.right;

        for (int size = desired; size >= minimum; size--) {
            int centerY = clamp(wispr.top + (wispr.height() - size) / 2,
                    screen.top, screen.bottom - size);
            int centerX = clamp(wispr.left + (wispr.width() - size) / 2,
                    screen.left, screen.right - size);

            Box left = fromSize(protectedArea.left - size, centerY, size);
            Box right = fromSize(protectedArea.right, centerY, size);
            Box above = fromSize(centerX, protectedArea.top - size, size);
            Box below = fromSize(centerX, protectedArea.bottom, size);

            Box[] options = rightSide
                    ? new Box[]{left, right, above, below}
                    : new Box[]{right, left, above, below};

            for (Box option : options) {
                if (screen.contains(option) && !option.intersects(protectedArea)) {
                    return option;
                }
            }
        }

        return null;
    }

    static Box manual(Box screen, Box verifiedWispr, boolean rightSide, int heightPercent,
                      int inset, int desired, int minimum, int gap) {
        if (screen == null || !screen.valid() || inset < 0 || gap < 0
                || minimum <= 0 || desired < minimum) {
            return null;
        }

        int height = clamp(heightPercent, 0, 100);

        for (int size = desired; size >= minimum; size--) {
            int x = rightSide ? screen.right - inset - size : screen.left + inset;
            int y = screen.top + (screen.height() - size) * height / 100;
            Box position = fromSize(x, y, size);

            if (screen.contains(position)
                    && (verifiedWispr == null || !position.intersects(verifiedWispr.expand(gap)))) {
                return position;
            }
        }

        return null;
    }

    private static Box fromSize(int x, int y, int size) {
        return new Box(x, y, x + size, y + size);
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(value, maximum));
    }
}
