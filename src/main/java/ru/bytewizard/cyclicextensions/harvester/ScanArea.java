package ru.bytewizard.cyclicextensions.harvester;

/**
 * Random access to the exact FLIB 0.2.9 square/height traversal.
 * Order: base plane first, X outer / Z inner, then one vertical plane at a time.
 * Stores only dimensions, never materializes a list of world positions.
 */
public record ScanArea(int radius, int signedHeight) {
    public ScanArea {
        if (radius < 0 || radius > 32 || signedHeight < -64 || signedHeight > 64) {
            throw new IllegalArgumentException("Invalid harvester dimensions");
        }
    }

    public int width() {
        return 2 * radius + 1;
    }

    public int planeSize() {
        return width() * width();
    }

    public int size() {
        return planeSize() * (Math.abs(signedHeight) + 1);
    }

    public int normalize(int index) {
        return index < 0 || index >= size() ? 0 : index;
    }

    public int xOffset(int index) {
        return (index % planeSize()) / width() - radius;
    }

    public int zOffset(int index) {
        return index % width() - radius;
    }

    public int yOffset(int index) {
        return (index / planeSize()) * Integer.signum(signedHeight);
    }
}
