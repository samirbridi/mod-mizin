package android.app; import android.content.*;
public class TaskInfo { public final android.content.res.Configuration configuration = null; public int taskId; public int displayId; public boolean isVisible; public Intent baseIntent; public ComponentName baseActivity, topActivity, origActivity, realActivity;
 public android.window.WindowContainerToken token; public int getWindowingMode(){return 0;} public int getActivityType(){return 0;} public android.content.res.Configuration getConfiguration(){return null;} }
