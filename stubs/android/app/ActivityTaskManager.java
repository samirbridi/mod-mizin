package android.app; import android.graphics.Rect;
public class ActivityTaskManager { public static IActivityTaskManager getService(){return null;}
 public static class RootTaskInfo extends TaskInfo { public Rect bounds; public int[] childTaskIds; public boolean visible; public int position; } }
