package com.andrebismara.tvtv;

import android.app.Application;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Saves the stack trace of a crash so the next launch can show it. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        final File f = new File(getFilesDir(), "crash.txt");
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String s = sw.toString();
                    if (s.length() > 1800) s = s.substring(0, 1800);
                    FileWriter w = new FileWriter(f);
                    w.write(s);
                    w.close();
                } catch (Throwable ignored) {
                    // best effort
                }
                if (old != null) old.uncaughtException(t, e);
            }
        });
    }
}
