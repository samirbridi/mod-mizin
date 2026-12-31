package android.hardware.input;
/** Existe do Android 14 em diante. */
public final class InputManagerGlobal { public static InputManagerGlobal getInstance(){return null;}
 public boolean injectInputEvent(android.view.InputEvent e, int mode){return false;}
 public android.view.InputMonitor monitorGestureInput(String name, int displayId){return null;} }
