/*
 *  Copyright (c) 2025 Amlogic, Inc. All rights reserved.
 *
 *  This source code is subject to the terms and conditions defined in the
 *  file 'LICENSE' which is part of this source code package.
 *
 *  Description:
 */

package com.droidlogic.dtvkit.inputsource.util;

import android.app.Service;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.util.Log;
import com.droidlogic.dtvkit.inputsource.R;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MediaPlayerUtil {
    private static final String TAG = MediaPlayerUtil.class.getSimpleName();
    private static volatile MediaPlayerUtil sInstance;
    private final Context mContext;
    private int mVolumeBarForPlayBack;
    private boolean mHasSetVolume = false;
    private MediaPlayer player;
    private MediaPlayStatus status = MediaPlayStatus.IDLE;
    private ExecutorService singleExecutor;
    private AudioManager mAudioManager;
    private boolean mIsInited = false;

    public static MediaPlayerUtil getInstance(Context Context) {
        if (sInstance == null) {
            synchronized (MediaPlayerUtil.class) {
                if (sInstance == null) {
                    sInstance = new MediaPlayerUtil(Context);
                }
            }
        }
        return sInstance;
    }

    public MediaPlayerUtil(Context context) {
        mContext = context.getApplicationContext();;
    }

    public void init() {
        if (mIsInited) {
            return;
        }
        Log.i(TAG,"init status " + status);
        mIsInited = true;
        if (singleExecutor == null) {
            singleExecutor = Executors.newSingleThreadExecutor();
        }
        mAudioManager = (AudioManager) mContext.getSystemService(Service.AUDIO_SERVICE);
        initPlay();
    }

    public void prepareResource() {
        if (status != MediaPlayStatus.IDLE && status != MediaPlayStatus.END && status != MediaPlayStatus.ERROR) {
            Log.i(TAG,"Playing now, no need to replay");
            return;
        }
        try {
            AssetFileDescriptor afd = mContext.getResources().openRawResourceFd(R.raw.ewbs);
            prepare(afd);
            afd.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void initPlay() {
        player = new MediaPlayer();
        status = MediaPlayStatus.IDLE;

        player.setOnCompletionListener(mediaPlayer -> {
            status = MediaPlayStatus.PLAYBACK_COMPLETED;
        });

        player.setOnErrorListener((mediaPlayer, i, i1) -> {
            status = MediaPlayStatus.ERROR;
            reset();
            return true;
        });

        player.setOnPreparedListener(mediaPlayer -> {
            status = MediaPlayStatus.PREPARED;
            start(false);
        });

    }

    private void prepare(AssetFileDescriptor audioPath) throws IOException {
        if (player != null) {
            reset();
        }

        if (status == MediaPlayStatus.IDLE) {
            assert player != null;
            player.setDataSource(audioPath);
            status = MediaPlayStatus.INITIALIZED;
        }

        if (player != null && (status == MediaPlayStatus.INITIALIZED || status == MediaPlayStatus.STOPPED)) {
            player.prepareAsync();
            status = MediaPlayStatus.PREPARING;
        }
    }

    private void start(boolean needAdjustVolume) {
        if (status == MediaPlayStatus.PREPARED || status == MediaPlayStatus.STARTED
                || status == MediaPlayStatus.PAUSED || status == MediaPlayStatus.PLAYBACK_COMPLETED) {
            singleExecutor.execute(() -> {
                player.start();
                status = MediaPlayStatus.STARTED;
                mVolumeBarForPlayBack = getMediaVolume();
                mHasSetVolume = needAdjustVolume;
                if (needAdjustVolume) {
                    setMediaVolume(mAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                }
                player.setVolume(1.0f, 1.0f);
                player.setLooping(true);
            });
        }
    }

    private void reset() {
        if (player != null) {
            player.reset();
        }
        status = MediaPlayStatus.IDLE;
    }

    private void release() {
        if (singleExecutor != null) {
            singleExecutor.execute(() -> {
                if (player != null) {
                    Log.i(TAG, "release");
                    player.release();
                    player = null;
                    mIsInited = false;
                    status = MediaPlayStatus.END;
                }
            });
        }
    }

    public void destroy() {
        Log.i(TAG,"destroy status " + status);
        if (mHasSetVolume) {
            setMediaVolume(mVolumeBarForPlayBack);
            mHasSetVolume = false;
        }
        release();
    }

    enum MediaPlayStatus {
        IDLE,
        INITIALIZED,
        PREPARING,
        PREPARED,
        STARTED,
        PAUSED,
        STOPPED,
        PLAYBACK_COMPLETED,
        ERROR,
        END
    }

    private int getMediaVolume(){
        return mAudioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
    }
    private void setMediaVolume(int volume){
        mAudioManager.setStreamVolume(AudioManager.STREAM_MUSIC,
                volume,
                AudioManager.FLAG_PLAY_SOUND
                        | AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
    }
}