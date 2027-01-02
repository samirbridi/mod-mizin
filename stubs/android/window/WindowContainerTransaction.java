package android.window; import android.graphics.Rect;
public final class WindowContainerTransaction { public WindowContainerTransaction(){}
 public WindowContainerTransaction setBounds(WindowContainerToken t, Rect r){return this;}
 public WindowContainerTransaction setWindowingMode(WindowContainerToken t, int m){return this;}
 public WindowContainerTransaction addRectInsetsProvider(WindowContainerToken t, Rect r, int[] types){return this;}
 public WindowContainerTransaction removeInsetsProvider(WindowContainerToken t, int[] types){return this;}
 public WindowContainerTransaction addInsetsSource(WindowContainerToken t, android.os.IBinder dono, int indice, int tipo, Rect r){return this;}
 public WindowContainerTransaction addInsetsSource(WindowContainerToken t, android.os.IBinder dono, int indice, int tipo, Rect r, Rect[] partes){return this;}
 public WindowContainerTransaction removeInsetsSource(WindowContainerToken t, android.os.IBinder dono, int indice, int tipo){return this;}
 public WindowContainerTransaction setSmallestScreenWidthDp(WindowContainerToken t, int w){return this;}
 public WindowContainerTransaction setScreenSizeDp(WindowContainerToken t, int w, int h){return this;}
 public WindowContainerTransaction reorder(WindowContainerToken t, boolean top){return this;} }
