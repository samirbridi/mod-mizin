package android.app; import android.content.Intent; import android.os.*; import java.util.List;
public interface IActivityTaskManager extends IInterface {
 List<ActivityTaskManager.RootTaskInfo> getAllRootTaskInfos() throws RemoteException;
 void registerTaskStackListener(ITaskStackListener l) throws RemoteException;
 void resizeTask(int id, android.graphics.Rect r, int modo) throws RemoteException;
 boolean removeTask(int id) throws RemoteException;
 int startActivityAsUser(IApplicationThread c, String pkg, String feat, Intent i, String type, IBinder to, String who, int code, int flags, ProfilerInfo p, Bundle o, int user) throws RemoteException; }
