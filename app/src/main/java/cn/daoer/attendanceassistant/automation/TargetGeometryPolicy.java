package cn.daoer.attendanceassistant.automation;

public final class TargetGeometryPolicy {
    private TargetGeometryPolicy() {
    }

    public static boolean isSafePunchCenter(
            float centerX,
            float centerY,
            int pageLeft,
            int pageTop,
            int pageRight,
            int pageBottom
    ) {
        int width = pageRight - pageLeft;
        int height = pageBottom - pageTop;
        if (width <= 0 || height <= 0) {
            return false;
        }
        float minY = pageTop + height * 0.20f;
        float maxY = pageTop + height * 0.92f;
        return centerX >= pageLeft
                && centerX <= pageRight
                && centerY >= minY
                && centerY <= maxY;
    }
}
