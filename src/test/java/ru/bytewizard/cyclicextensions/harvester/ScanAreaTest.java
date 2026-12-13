package ru.bytewizard.cyclicextensions.harvester;

public final class ScanAreaTest {
    public static void main(String[] args) {
        long checked = 0;
        for (int radius = 0; radius <= 32; radius++) {
            for (int h = -64; h <= 64; h++) {
                ScanArea area = new ScanArea(radius, h);
                int index = 0;
                for (int plane = 0; plane <= Math.abs(h); plane++) {
                    for (int x = -radius; x <= radius; x++) {
                        for (int z = -radius; z <= radius; z++) {
                            if (area.xOffset(index) != x || area.zOffset(index) != z
                                    || area.yOffset(index) != plane * Integer.signum(h)) {
                                throw new AssertionError("Wrong offset at " + radius + "/" + h + "/" + index);
                            }
                            index++;
                        }
                    }
                }
                if (index != area.size() || area.normalize(-1) != 0
                        || area.normalize(index) != 0 || area.normalize(index - 1) != index - 1) {
                    throw new AssertionError("Invalid size or cursor wrap");
                }
                checked += index;
            }
        }
        System.out.println("Verified scan coordinates: " + checked);
    }
}
