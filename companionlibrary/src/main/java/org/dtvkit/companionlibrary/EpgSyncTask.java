package org.dtvkit.companionlibrary;

import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.ACTION_SYNC_STATUS_CHANGED;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_ERROR_REASON;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_INPUT_ID;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_SYNC_CURRENT_PLAY_CHANNEL_ID;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_SYNC_FROM;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_SYNC_REASON;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.ERROR_EPG_SYNC_CANCELED;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_BY_OTHER;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_BY_SCAN;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_ERROR;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_FINISHED;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_REASON;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_STARTED;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_STATUS;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_DB_STATUS;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_DB_UPDATED;
import static com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService.SYNC_DB_NOT_UPDATED;


import android.content.ContentProviderClient;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Intent;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.os.SystemProperties;
import android.content.pm.PackageManager;
import android.support.v4.content.LocalBroadcastManager;
import android.text.TextUtils;
import android.util.Log;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.Program;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class EpgSyncTask {
    private static final int BATCH_OPERATION_COUNT = 50;
    private final String TAG = EpgSyncTask.class.getSimpleName();
    private final boolean DEBUG = false;
    private final ThreadFactory sThreadFactory = new NamedThreadFactory("EpgSyncTask");
    private final ExecutorService CHANNEL_EXECUTOR = Executors.newFixedThreadPool(1, sThreadFactory);
    private final ExecutorService EPG_EXECUTOR = Executors.newFixedThreadPool(1, sThreadFactory);
    private final EpgSyncJobService mMainService;
    private boolean mUpdateChannelDb = false;
    private FutureTask<String> mChannelTask;
    private FutureTask<String> mEventTask;

    public EpgSyncTask(EpgSyncJobService service) {
        mMainService = service;
    }

    public void run(Intent intent) {
        synchronized (this) {
            if (intent == null) {
                if (mChannelTask != null) {
                    mChannelTask.cancel(true);
                }
                if (mEventTask != null) {
                    mEventTask.cancel(true);
                }
                Log.w(TAG, "intent is null!");
                return;
            }
            String inputId = intent.getStringExtra("inputId");
            PersistableBundle persistableBundle = new PersistableBundle();
            persistableBundle.putString(EpgSyncJobService.BUNDLE_KEY_INPUT_ID, inputId);
            persistableBundle.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_NOW_NEXT,
                    intent.getBooleanExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_NOW_NEXT, false));
            persistableBundle.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_CHANNEL,
                    intent.getBooleanExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_CHANNEL, false));
            persistableBundle.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_REASON,
                    intent.getBooleanExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_REASON, false));
            persistableBundle.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM,
                    intent.getStringExtra(BUNDLE_KEY_SYNC_FROM));
            persistableBundle.putInt(BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY,
                    intent.getIntExtra(BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, -1));
            persistableBundle.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL,
                    intent.getBooleanExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, true));
            persistableBundle.putLong(EpgSyncJobService.BUNDLE_KEY_SYNC_CURRENT_PLAY_CHANNEL_ID,
                    intent.getLongExtra(BUNDLE_KEY_SYNC_CURRENT_PLAY_CHANNEL_ID, -1));
            Bundle parameters = intent.getBundleExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS);
            if (parameters != null) {
                Set<String> keySet = parameters.keySet();
                Object obj;
                for (String key : keySet) {
                    obj = parameters.get(key);
                    if (obj != null) {
                        if (obj instanceof Boolean) {
                            persistableBundle.putBoolean(key, (boolean) obj);
                        } else if (obj instanceof String) {
                            persistableBundle.putString(key, (String) obj);
                        } else if (obj instanceof Long) {
                            persistableBundle.putLong(key, (long) obj);
                        } else if (obj instanceof Integer) {
                            persistableBundle.putInt(key, (int) obj);
                        } else {
                            Log.w(TAG, "not support for " + obj);
                        }
                    }
                }
                Log.d(TAG, "BUNDLE_KEY_SYNC_PARAMETERS -> " + parameters);
            }
            String signalType = persistableBundle.getString(BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE);
            if (TextUtils.isEmpty(signalType)) {
                String type = TvContractUtils.toSignalType(EpgSyncJobService.getChannelTypeFilter());
                persistableBundle.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, type);
            }
            boolean syncChannel = intent.getBooleanExtra(BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, true);
            if (syncChannel) {
                if (mChannelTask != null) {
                    Log.i(TAG, "cancel ChannelTask " + mChannelTask.cancel(true)
                            + ", reason:" + intent.getStringExtra(BUNDLE_KEY_SYNC_FROM));
                }
                mChannelTask = new FutureTask<>(new EpgCallable(persistableBundle));
                CHANNEL_EXECUTOR.execute(mChannelTask);
            } else {
                if (TextUtils.isEmpty(inputId)) {
                    Log.i(TAG, "InputId is null, skip sync epg");
                }
                ProgramUpdateUriList.updateList(mMainService.getEpgUpdateUriList());
                if (mEventTask == null || mEventTask.isDone()) {
                    mEventTask = new FutureTask<>(new EventCallable(persistableBundle));
                    EPG_EXECUTOR.execute(mEventTask);
                } else {
                    Log.i(TAG, "mEventTask is running, update ProgramUpdateUriList only");
                }
            }
        }
    }

    private static class NamedThreadFactory implements ThreadFactory {
        private final AtomicInteger mCount = new AtomicInteger(0);
        private final ThreadFactory mDefaultThreadFactory;
        private final String mPrefix;

        public NamedThreadFactory(final String prefix) {
            mDefaultThreadFactory = Executors.defaultThreadFactory();
            mPrefix = prefix + "-";
        }

        @Override
        public Thread newThread(final Runnable runnable) {
            final Thread thread = mDefaultThreadFactory.newThread(runnable);
            thread.setName(mPrefix + mCount.getAndIncrement());
            return thread;
        }
    }

    private class EventCallable implements Callable<String> {
        private final PersistableBundle mBundle;

        public EventCallable(PersistableBundle bundle) {
            mBundle = bundle;
        }

        @Override
        public String call() {
            String mInputId = mBundle.getString(BUNDLE_KEY_INPUT_ID);

            if (isCanceled()) {
                return "ERROR_EPG_SYNC_CANCELED";
            }

            if (!ProgramUpdateUriList.hasUriInQueue()) {
                return "ERROR_NO_CHANNELS";
            }

            Log.i(TAG, "EventTask started " + this);
            long startSystemMills = System.currentTimeMillis();
            String dvbUri = ProgramUpdateUriList.getNextSyncUri();
            while (dvbUri != null) {
                if (DEBUG) {
                    Log.d(TAG, "Update program of channel " + dvbUri);
                }
                Channel channel = TvContractUtils.getChannelWithDvbUri(mMainService.getApplicationContext().getContentResolver(), mInputId, dvbUri);
                if (channel == null) {
                    Log.w(TAG, "No channel for " + dvbUri);
                    ProgramUpdateUriList.markHandled(dvbUri);
                    dvbUri = ProgramUpdateUriList.getNextSyncUri();
                    continue;
                }
                Uri channelUri = TvContract.buildChannelUri(channel.getId());

                /* Check whether the job has been canceled */
                if (isCanceled()) {
                    Log.w(TAG, "EventTask canceled " + this);
                    return "ERROR_EPG_SYNC_CANCELED";
                }
                /* Get the programs */
                List<Program> programs = mMainService.getAllProgramsForChannel(channelUri,  channel);
                if (!programs.isEmpty()) {
                    /* Set channel ids if not set */
                    for (int index = 0; index < programs.size(); index++) {
                        if (programs.get(index).getChannelId() == -1) {
                            programs.set(index,
                                    new Program.Builder(programs.get(index))
                                            .setChannelId(channel.getId())
                                            .setSignalType(TvContractUtils.dvbSourceToInt(channel.getType()))
                                            .build());
                        }
                    }
                }

                /* Double check whether the job has been canceled */
                if (isCanceled()) {
                    Log.w(TAG, "EventTask canceled " + this);
                    return "ERROR_EPG_SYNC_CANCELED";
                }
                int ret = updatePrograms(channelUri, programs);
                try {
                    Thread.sleep(10);
                } catch (InterruptedException ignored) {}

                ProgramUpdateUriList.markHandled(dvbUri);
                dvbUri = ProgramUpdateUriList.getNextSyncUri();
            }
            Log.i(TAG, "EventTask End costTime=" + (System.currentTimeMillis() - startSystemMills) + "ms" + ", " + this);
            return "OK";
        }

        private boolean isCanceled() {
            return Thread.currentThread().isInterrupted();
        }

        /**
         * Updates the system database, TvProvider, with the given programs.
         *
         * <p>If there is any overlap between the given and existing programs, the existing ones
         * will be updated with the given ones if they have the same title or replaced.
         *
         * @param channelUri  The channel where the program info will be added.
         * @param newPrograms A list of {@link Program} instances which includes program
         *                    information.
         * @return error code.
         */
        public int updatePrograms(Uri channelUri, List<Program> newPrograms) {
            final int fetchedProgramsCount = newPrograms.size();
            // If newPrograms is empty, only old program data will be deleted
            long channelId = ContentUris.parseId(channelUri);
            if (fetchedProgramsCount == 0) {
                ContentResolver resolver = mMainService.getContentResolver();
                int rows = resolver.delete(
                        TvContract.Programs.CONTENT_URI,
                        TvContract.Programs.COLUMN_CHANNEL_ID + "=?",
                        new String[] { String.valueOf(channelId) });
                return 0;
            }
            List<Program> oldPrograms = TvContractUtils.getPrograms(mMainService.getContentResolver(), channelUri);
            HashMap<Integer, Program> oldEventIdMap = new HashMap<>();
            for (Program program : oldPrograms) {
                oldEventIdMap.put(program.getEventId(), program);
            }
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            int stable = 0;
            int update = 0;
            int insert = 0;
            int delete = 0;
            long currentStreamTime = mMainService.getDTVRealTime();
            for (Program newProgram: newPrograms) {
                int eventId = newProgram.getEventId();
                if (oldEventIdMap.containsKey(eventId)) {
                    Program oldProgram = oldEventIdMap.get(eventId);
                    if (newProgram.equals(oldProgram)) {
                        stable++;
                    } else {
                        update++;
                        ops.add(ContentProviderOperation.newUpdate(
                                        TvContract.buildProgramUri(oldProgram.getId()))
                                .withValues(newProgram.toContentValues())
                                .build());
                    }
                    oldEventIdMap.remove(eventId);
                } else {
                    insert++;
                    ops.add(ContentProviderOperation.newInsert(
                                    TvContract.Programs.CONTENT_URI)
                            .withValues(newProgram.toContentValues())
                            .build());
                }
            }
            // delete not expired old programs that are not in newPrograms,
            for (Program oldProgram : oldEventIdMap.values()) {
                if (oldProgram.getEndTimeUtcMillis() > currentStreamTime) {
                    delete++;
                    ops.add(ContentProviderOperation.newDelete(
                                    TvContract.buildProgramUri(oldProgram.getId()))
                            .build());
                } else if (SystemProperties.getInt("ro.vendor.platform.is.gtv_tv_ref", 0) == 0) {
                    // VTP:5829565, need show old epg,
                    // TODO:HbbTv can filter current & future epg itself?
                    delete++;
                    ops.add(ContentProviderOperation.newDelete(
                                    TvContract.buildProgramUri(oldProgram.getId()))
                            .build());
                }
            }
            Log.i(TAG, "updatePrograms stable = "
                    + stable + ", update = "
                    + update + ", insert = "
                    + insert + ", delete = "
                    + delete + ", for channelId = " + channelId);
            for (int i = 0; i < ops.size(); i += BATCH_OPERATION_COUNT) {
                int toIndex =
                        Math.min((i + BATCH_OPERATION_COUNT), ops.size());
                ArrayList<ContentProviderOperation> batchOps =
                        new ArrayList<>(ops.subList(i, toIndex));
                if (DEBUG) {
                    Log.d(TAG, "updatePrograms from fromIndex " + i + " to " + toIndex);
                }
                try {
                    mMainService.getContentResolver().applyBatch(TvContract.AUTHORITY, batchOps);
                } catch (Exception e) {
                    Log.e(TAG, "updatePrograms Failed = " + e.getMessage());
                }
            }
            return 0;
        }
    }

    private class EpgCallable implements Callable<String> {
        private final PersistableBundle mBundle;
        private boolean mUpdateByScan;
        private String mInputId;
        private long mStartTime = 0;

        public EpgCallable(PersistableBundle bundle) {
            mBundle = bundle;
        }

        private void startCall() {
            Log.i(TAG, "Send SYNC_STARTED broadcast");
            Intent intent = new Intent(ACTION_SYNC_STATUS_CHANGED);
            intent.putExtra(BUNDLE_KEY_INPUT_ID, mBundle.getString(BUNDLE_KEY_INPUT_ID));
            intent.putExtra(SYNC_STATUS, SYNC_STARTED);
            LocalBroadcastManager.getInstance(mMainService.getApplicationContext()).sendBroadcast(intent);
            mStartTime = System.currentTimeMillis();
            mUpdateChannelDb = false;
        }

        private void endCall(int reason) {
            Log.i(TAG, "finishEpgSync reason = " + reason + ", mUpdateByScan = " + mUpdateByScan);
            Intent intent = new Intent(ACTION_SYNC_STATUS_CHANGED);
            intent.putExtra(BUNDLE_KEY_INPUT_ID, mInputId);
            intent.putExtra(BUNDLE_KEY_SYNC_FROM, mBundle.getString(BUNDLE_KEY_SYNC_FROM));
            if (reason != 0) {
                intent.putExtra(SYNC_STATUS, SYNC_ERROR);
                intent.putExtra(BUNDLE_KEY_ERROR_REASON, reason);
            } else {
                intent.putExtra(SYNC_STATUS, SYNC_FINISHED);
                if (mUpdateByScan) {
                    intent.putExtra(SYNC_REASON, SYNC_BY_SCAN);
                } else {
                    intent.putExtra(SYNC_REASON, SYNC_BY_OTHER);
                }
                if (mUpdateChannelDb) {
                    intent.putExtra(SYNC_DB_STATUS, SYNC_DB_UPDATED);
                } else {
                    intent.putExtra(SYNC_DB_STATUS, SYNC_DB_NOT_UPDATED);
                }
            }
            if (mStartTime > 0) {
                Log.i(TAG, "costTime=" + (System.currentTimeMillis() - mStartTime) + "ms");
            }
            Log.i(TAG, "Send SYNC_FINISHED broadcast");
            LocalBroadcastManager.getInstance(mMainService.getApplicationContext()).sendBroadcast(intent);
            if (isTvInteractivePackageInstalled()) {
                mMainService.sendBroadcast(intent);
            }
            String signallType = mBundle.getString(BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE);
            if (reason == 0 && !"ATV".equals(signallType)) {
                getEventList();
            }
        }

        private boolean isCancelled() {
            return Thread.currentThread().isInterrupted();
        }

        private boolean isTvInteractivePackageInstalled() {
            boolean installed = false;
            try {
                mMainService.getPackageManager().getPackageInfo("com.amlogic.interactive", 0);
                installed = true;
            } catch (PackageManager.NameNotFoundException e) {
                installed = false;
            }
            Log.d(TAG,"isTvInteractivePackageInstalled installed = " + installed);
            return installed;
        }

        public int doInBackground() {
            mInputId = mBundle.getString(BUNDLE_KEY_INPUT_ID);
            mUpdateByScan = mBundle.getBoolean(BUNDLE_KEY_SYNC_REASON, false);
            String syncSignalType = mBundle.getString(BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, null);
            boolean syncCurrent = !TextUtils.equals("full", syncSignalType);
            boolean updateChannel = mBundle.getBoolean(BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, true);
            int frequency = mBundle.getInt(BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, -1);
            Log.d(TAG, "doInBackground :: syncSignalType:" + syncSignalType
                + ", frequency:" + frequency
                + ", mInputId:" + mInputId
                + ", updateChannel:" + updateChannel);
            if (TextUtils.isEmpty(mInputId) && syncCurrent) {
                mInputId = mMainService.getTvInputId();
            }

            if (isCancelled()) {
                return ERROR_EPG_SYNC_CANCELED;
            }
            if (syncCurrent) {
                if (!TextUtils.isEmpty(syncSignalType) && !mMainService.checkSignalTypesMatch(syncSignalType)) {
                    //dvb source changed, should cancel this job
                    return ERROR_EPG_SYNC_CANCELED;
                }
            }

            if (updateChannel) {
                try {
                    final List<Channel> tvChannels = mMainService.getChannels(syncCurrent);
                    ContentProviderClient tvProvider = null;
                    int waitTime = 10;
                    while (TextUtils.equals("full", syncSignalType) && tvProvider == null) {
                        tvProvider = mMainService.getContentResolver()
                                .acquireContentProviderClient(TvContract.AUTHORITY);
                        if (tvProvider != null) {
                            tvProvider.close();
                        } else {
                            Log.i(TAG, "wait TvProvider ready " + waitTime);
                            waitTime--;
                            if (waitTime > 0) {
                                Thread.sleep(TimeUnit.SECONDS.toMillis(1));
                            } else {
                                Log.w(TAG, "TvProvider not run");
                                return ERROR_EPG_SYNC_CANCELED;
                            }
                        }
                    }
                    List<String> newlyInsertedUris = new ArrayList<>();
                    mUpdateChannelDb = TvContractUtils.updateChannels(mMainService, mInputId, tvChannels, mBundle, newlyInsertedUris);
                    if (!newlyInsertedUris.isEmpty()) {
                        Log.i(TAG, "New channels inserted: " + newlyInsertedUris.size() + ", adding to ProgramUpdateUriList");
                        ProgramUpdateUriList.addUris(newlyInsertedUris);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    return ERROR_EPG_SYNC_CANCELED;
                }
            }
            return 0;
        }

        @Override
        public String call() {
            startCall();
            int ret = doInBackground();
            endCall(ret);
            return Integer.toString(ret);
        }

        private void getEventList() {
            String syncSignalType = mBundle.getString(BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, null);
            PersistableBundle persistableBundle = new PersistableBundle();
            persistableBundle.putString(EpgSyncJobService.BUNDLE_KEY_INPUT_ID, mInputId);
            persistableBundle.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, syncSignalType);
            persistableBundle.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, false);
            persistableBundle.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, "finishEpgSync");
            if (mEventTask != null) {
                Log.i(TAG, "cancel EventTask " + mEventTask.cancel(true));
            }
            mEventTask = new FutureTask<>(new EventCallable(persistableBundle));
            EPG_EXECUTOR.execute(mEventTask);
        }
    }
}
