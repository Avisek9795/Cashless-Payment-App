package com.example.cm30cashless.event;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class EventLogger {
    private static final String TAG = "EventLogger";
    private static EventLogger instance;

    private Context context;
    private ThreadPoolExecutor executor;
    private SimpleDateFormat timestampFormat;
    private File logFile;

    private static final int LOG_RETENTION_DAYS = 7;

    public static synchronized EventLogger getInstance() {
        if (instance == null) {
            instance = new EventLogger();
        }
        return instance;
    }

    private EventLogger() {
        this.timestampFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
        this.executor = new ThreadPoolExecutor(1, 1, 30L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(100));
    }

    public void initialize(Context context) {
        this.context = context.getApplicationContext();
        initializeLogFile();
        logSystem("EventLogger initialized");
    }

    private void initializeLogFile() {
        try {
            File logsDir = new File(context.getExternalFilesDir(null), "logs");
            if (!logsDir.exists()) {
                logsDir.mkdirs();
            }

            String filename = "cm30_cashless_" +
                    new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".log";
            logFile = new File(logsDir, filename);

            // Write header
            writeToFile("=== CM30 Cashless Application Log ===\n");
            writeToFile("Started: " + new Date() + "\n");
            writeToFile("=====================================\n\n");

        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize log file", e);
        }
    }

    public void logSystem(String message) {
        String logEntry = formatLogEntry("SYSTEM", message);
        Log.i(TAG, logEntry);
        writeToFile(logEntry);
    }

    public void logTransaction(String message) {
        String logEntry = formatLogEntry("TRANSACTION", message);
        Log.i(TAG, logEntry);
        writeToFile(logEntry);
    }

    public void logConfiguration(String message) {
        String logEntry = formatLogEntry("CONFIG", message);
        Log.i(TAG, logEntry);
        writeToFile(logEntry);
    }

    public void logError(String message) {
        String logEntry = formatLogEntry("ERROR", message);
        Log.e(TAG, logEntry);
        writeToFile(logEntry);
    }

    public void logCommunication(String message) {
        String logEntry = formatLogEntry("COMM", message);
        Log.d(TAG, logEntry);
        writeToFile(logEntry);
    }

    private String formatLogEntry(String category, String message) {
        return String.format("[%s] [%s] %s\n",
                timestampFormat.format(new Date()), category, message);
    }

    private void writeToFile(final String logEntry) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (logFile == null) return;

                FileOutputStream fos = null;
                try {
                    fos = new FileOutputStream(logFile, true);
                    fos.write(logEntry.getBytes());
                    fos.flush();
                } catch (IOException e) {
                    Log.e(TAG, "Failed to write to log file", e);
                } finally {
                    if (fos != null) {
                        try { fos.close(); } catch (IOException e) { }
                    }
                }
            }
        });
    }

    public String getLogFilePath() {
        return logFile != null ? logFile.getAbsolutePath() : "No log file";
    }

    public void cleanupOldLogs() {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    File logsDir = new File(context.getExternalFilesDir(null), "logs");
                    if (!logsDir.exists()) return;

                    File[] logFiles = logsDir.listFiles();
                    if (logFiles == null) return;

                    long cutoffTime = System.currentTimeMillis() - (LOG_RETENTION_DAYS * 24 * 60 * 60 * 1000);

                    for (File file : logFiles) {
                        if (file.lastModified() < cutoffTime) {
                            file.delete();
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Failed to cleanup old logs", e);
                }
            }
        });
    }
}