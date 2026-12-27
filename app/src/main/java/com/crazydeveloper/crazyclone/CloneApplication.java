package com.crazydeveloper.crazyclone;

import android.app.Application;
import android.content.Context;
import com.crazydeveloper.crazyclone.utils.CloneProfile;
import com.crazydeveloper.crazyclone.utils.CrashLog;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.configuration.AppLifecycleCallback;
import top.niunaijun.blackbox.app.configuration.ClientConfiguration;

public class CloneApplication extends Application {
    @Override
    protected void attachBaseContext(final Context base) {
        super.attachBaseContext(base);
        CrashLog.init(base);
        CrashLog.install();
        CloneProfile.init(base);
        try {
            BlackBoxCore.get().closeCodeInit();
            BlackBoxCore.get().onBeforeMainApplicationAttach(this, base);
            BlackBoxCore.get().doAttachBaseContext(base, new ClientConfiguration() {
                @Override
                public String getHostPackageName() {
                    return base.getPackageName();
                }

                @Override
                public boolean isEnableDaemonService() {
                    return false;
                }

                @Override
                public String getLogSenderChatId() {
                    return "";
                }
            });
            BlackBoxCore.get().onAfterMainApplicationAttach(this, base);
            BlackBoxCore.get().addAppLifecycleCallback(new AppLifecycleCallback() {
                @Override
                public void beforeCreateApplication(String packageName, String processName, Context context, int userId) {
                    CloneProfile.applyDevice(userId);
                }
            });
        } catch (Throwable e) {
            CrashLog.save("Engine attach", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            BlackBoxCore.get().doCreate();
        } catch (Throwable e) {
            CrashLog.save("Engine start", e);
        }
        CrashLog.install();
    }
}
