package android.graphics;

public class Matrix {
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
    public void setValues(float[] v) { t = new java.awt.geom.AffineTransform(v[0], v[3], v[1], v[4], v[2], v[5]); }
}
