/*
 * Copyright 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modifications copyright (C) 2018 DTVKit
 */
package com.droidlogic.dtvkit.companionlibrary.model;

import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.database.Cursor;
import android.media.tv.TvContentRating;
import android.media.tv.TvContract;
import android.text.TextUtils;
import android.util.Log;

import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.Program;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.Objects;

/**
 * A convenience class to create and insert information about previously recorded programs into the
 * database.
 */
public class RecordedProgram {
    /**
     * @hide
     */
    public static final String[] PROJECTION = new String[] {
            TvContract.RecordedPrograms._ID,
            TvContract.RecordedPrograms.COLUMN_INPUT_ID,
            TvContract.RecordedPrograms.COLUMN_CHANNEL_ID,
            TvContract.RecordedPrograms.COLUMN_TITLE,
            TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS,
            TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS,
            TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_URI,
            TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_BYTES,
            TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS,
            TvContract.RecordedPrograms.COLUMN_INTERNAL_PROVIDER_DATA,
    };

    private static final String TAG = "RecordedProgram";

    private static final int INVALID_INT_VALUE = -1;

    private long mId;
    private String mInputId;
    private long mChannelId;
    private String mTitle;
    private long mStartTimeUtcMillis;
    private long mEndTimeUtcMillis;
    private String mRecordingDataUri;
    private long mRecordingDataBytes;
    private long mRecordingDurationMillis;
    private byte[] mInternalProviderData;

    //define key
    public static final String RECORD_FILE_PATH = "record_file_path";
    public static final String RECORD_DISK_ID = "disk_id";
    public static final String RECORD_SERVICE_URI = "serviceuri";
    public static final String RECORD_STORAGE_EXIST = "record_storage_exist";
    public static final String RECORD_SERVICE_TYPE = "record_service_type";
    public static final String RECORD_LOCKED = "isLocked";

    private RecordedProgram() {
        this.mChannelId = INVALID_INT_VALUE;
        this.mId = INVALID_INT_VALUE;
        this.mStartTimeUtcMillis = INVALID_INT_VALUE;
        this.mEndTimeUtcMillis = INVALID_INT_VALUE;
        this.mRecordingDurationMillis = INVALID_INT_VALUE;
    }

    private void copyFrom(RecordedProgram other) {
        if (this == other) {
            return;
        }
        mId = other.mId;
        mInputId = other.mInputId;
        mChannelId = other.mChannelId;
        mTitle = other.mTitle;
        mStartTimeUtcMillis = other.mStartTimeUtcMillis;
        mEndTimeUtcMillis = other.mEndTimeUtcMillis;
        mRecordingDataUri = other.mRecordingDataUri;
        mRecordingDurationMillis = other.mRecordingDurationMillis;
        mInternalProviderData = other.mInternalProviderData;
        mRecordingDataBytes = other.mRecordingDataBytes;
    }

    @Override
    public String toString() {
        return "id=" + mId + ", title=" + mTitle + ", startTime=" + mStartTimeUtcMillis
                + ", endTime=" + mEndTimeUtcMillis + ", data=" + getInternalProviderData();
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_CHANNEL_ID} for the
     * RecordedProgram.
     */
    public long getChannelId() {
        return mChannelId;
    }

    public void setId(long id) {
        mId = id;
    }
    /**
     * @return The value of {@link TvContract.RecordedPrograms#_ID} for the RecordedProgram.
     */
    public long getId() {
        return mId;
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_INPUT_ID} for the
     * RecordedProgram.
     */
    public String getInputId() {
        return mInputId;
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_INTERNAL_PROVIDER_DATA} for
     * the RecordedProgram.
     */
    public InternalProviderData getInternalProviderData() {
        if (mInternalProviderData != null) {
            try {
                return new InternalProviderData(mInternalProviderData);
            } catch (InternalProviderData.ParseException e) {
                throw new IllegalArgumentException(e.getMessage());
            }
        }
        return null;
    }

     /**
      * @return The value of {@link TvContract.RecordedPrograms#COLUMN_RECORDING_DATA_BYTES} for
      * the RecordedProgram.
      */
     public long getRecordingDataBytes() {
         return mRecordingDataBytes;
     }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_RECORDING_DATA_URI} for the
     * RecordedProgram.
     */
    public String getRecordingDataUri() {
        return mRecordingDataUri;
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_RECORDING_DURATION_MILLIS} for
     * the RecordedProgram.
     */
    public long getRecordingDurationMillis() {
        return mRecordingDurationMillis;
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_START_TIME_UTC_MILLIS} for the
     * RecordedProgram.
     */
    public long getStartTimeUtcMillis() {
        return mStartTimeUtcMillis;
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_END_TIME_UTC_MILLIS} for the
     * RecordedProgram.
     */
    public long getEndTimeUtcMillis() {
        return mEndTimeUtcMillis;
    }

    /**
     * @return The value of {@link TvContract.RecordedPrograms#COLUMN_TITLE} for the
     * RecordedProgram.
     */
    public String getTitle() {
        return mTitle;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof RecordedProgram) {
            RecordedProgram program = (RecordedProgram) obj;
            return program.mRecordingDataUri.equals(mRecordingDataUri);
        }
        return false;
    }

    @Override
    public int hashCode() {
        return Objects.hash(mRecordingDataUri);
    }


    /**
     * @return The fields of the RecordedProgram in the ContentValues format to be easily inserted
     * into the TV Input Framework database.
     * @hide
     */
    @SuppressLint("WrongConstant")
    public ContentValues toContentValues() {
        ContentValues values = new ContentValues();
        if (mId != INVALID_INT_VALUE) {
            values.put(TvContract.RecordedPrograms._ID, mId);
        } else {
            values.putNull(TvContract.RecordedPrograms._ID);
        }
        if (!TextUtils.isEmpty(mInputId)) {
            values.put(TvContract.RecordedPrograms.COLUMN_INPUT_ID, mInputId);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_INPUT_ID);
        }
        if (mChannelId != INVALID_INT_VALUE) {
            values.put(TvContract.RecordedPrograms.COLUMN_CHANNEL_ID, mChannelId);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_CHANNEL_ID);
        }
        if (!TextUtils.isEmpty(mTitle)) {
            values.put(TvContract.RecordedPrograms.COLUMN_TITLE, mTitle);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_TITLE);
        }
        if (mStartTimeUtcMillis > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS,
                    mStartTimeUtcMillis);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS);
        }
        if (mEndTimeUtcMillis > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS, mEndTimeUtcMillis);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS);
        }
        values.put(TvContract.RecordedPrograms.COLUMN_SEARCHABLE, 1);
        if (!TextUtils.isEmpty(mRecordingDataUri)) {
            values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_URI, mRecordingDataUri);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_URI);
        }
        if (mRecordingDataBytes > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_BYTES, mRecordingDataBytes);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_BYTES);
        }
        if (mRecordingDurationMillis > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS,
                    mRecordingDurationMillis);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS);
        }
        if (mInternalProviderData != null && mInternalProviderData.length > 0) {
            values.put(TvContract.RecordedPrograms.COLUMN_INTERNAL_PROVIDER_DATA,
                    mInternalProviderData);
        } else {
            values.putNull(TvContract.RecordedPrograms.COLUMN_INTERNAL_PROVIDER_DATA);
        }
        return values;
    }

    public ContentValues toUpdateContentValues() {
        ContentValues values = new ContentValues();
        if (mStartTimeUtcMillis > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS, mStartTimeUtcMillis);
        }

        if (mEndTimeUtcMillis > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS, mEndTimeUtcMillis);
        }

        if (mRecordingDurationMillis > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS,
                    mRecordingDurationMillis);
        }

        if (!TextUtils.isEmpty(mRecordingDataUri)) {
            values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_URI, mRecordingDataUri);
        }

        if (mRecordingDataBytes > -1) {
            values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_BYTES, mRecordingDataBytes);
        }

        if (mInternalProviderData != null && mInternalProviderData.length > 0) {
            values.put(TvContract.RecordedPrograms.COLUMN_INTERNAL_PROVIDER_DATA,
                    mInternalProviderData);
        }

        return values;
    }

    public static RecordedProgram fromJson(JSONObject object, int diskId, String mountPath, String inputId, long id, boolean isLocked) {
        String title = object.optString("name");
        if (TextUtils.isEmpty(title)) {
            title = object.optString("service");
        }
        InternalProviderData data = new InternalProviderData();
        try {
            data.put(RECORD_FILE_PATH, mountPath);
            data.put(RECORD_DISK_ID, diskId);
            data.put(RECORD_SERVICE_URI, object.optString(RECORD_SERVICE_URI));
            data.put(RECORD_LOCKED, isLocked ? 1 : 0);
            data.put(RECORD_SERVICE_TYPE,
                    object.optBoolean("audio_only")
                            ? TvContract.Channels.SERVICE_TYPE_AUDIO
                            : TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO);
        } catch (InternalProviderData.ParseException ignored) {
        }

        return new Builder()
                .setId(id)
                .setInputId(inputId)
                .setRecordingDataUri(object.optString("uri"))
                .setRecordingDataBytes(object.optLong("size"))
                .setTitle(title)
                .setStartTimeUtcMillis(object.optLong("date") * 1000)
                .setEndTimeUtcMillis(object.optLong("date") * 1000
                        + object.optLong("length") * 1000)
                .setRecordingDurationMillis(object.optLong("length") * 1000)
                .setInternalProviderData(data)
                .build();
    }

    /**
     * Creates a RecordedProgram object from a cursor including the fields defined in
     * {@link TvContract.RecordedPrograms}.
     *
     * @param cursor A row from the TV Input Framework database.
     * @return A RecordedProgram with the values taken from the cursor.
     * @hide
     */
    public static RecordedProgram fromCursor(Cursor cursor) {
        Builder builder = new Builder();
        int index = 0;
        if (!cursor.isNull(index)) {
            builder.setId(cursor.getInt(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setInputId(cursor.getString(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setChannelId(cursor.getInt(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setTitle(cursor.getString(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setStartTimeUtcMillis(cursor.getLong(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setEndTimeUtcMillis(cursor.getLong(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setRecordingDataUri(cursor.getString(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setRecordingDataBytes(cursor.getLong(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setRecordingDurationMillis(cursor.getLong(index));
        }
        if (!cursor.isNull(++index)) {
            builder.setInternalProviderData(cursor.getBlob(index));
        }
        return builder.build();
    }

    /**
     * This Builder class simplifies the creation of a {@link RecordedProgram} object.
     */
    public static class Builder {
        private final RecordedProgram mRecordedProgram;

        /**
         * Creates a new Builder object.
         */
        public Builder() {
            mRecordedProgram = new RecordedProgram();
        }

        /**
         * Creates a new Builder object with values copied from another RecordedProgram.
         * @param other The RecordedProgram you're copying from.
         */
        public Builder(RecordedProgram other) {
            mRecordedProgram = new RecordedProgram();
            mRecordedProgram.copyFrom(other);
        }

        /**
         * Creates a new Builder object with values copied from another RecordedProgram.
         * @param updatedProgram The RecordedProgram you're copying from.
         */
        public Builder(RecordedProgram updatedProgram, long id, long channelId) {
            mRecordedProgram = new RecordedProgram();
            mRecordedProgram.copyFrom(updatedProgram);
            mRecordedProgram.mId = id;
            mRecordedProgram.mChannelId = channelId;
        }

        /**
         * Creates a new Builder object with values originally from a Program.
         * @param playingProgram The Program you're copying values from.
         */
        public Builder(Program playingProgram) {
            mRecordedProgram = new RecordedProgram();
            setAudioLanguages(playingProgram.getAudioLanguages());
            setBroadcastGenres(playingProgram.getBroadcastGenres());
            setCanonicalGenres(playingProgram.getCanonicalGenres());
            setChannelId(playingProgram.getChannelId());
            setContentRatings(playingProgram.getContentRatings());
            if (playingProgram.getEpisodeNumber() != null) {
                setEpisodeDisplayNumber(playingProgram.getEpisodeNumber(),
                        Integer.parseInt(playingProgram.getEpisodeNumber()));
            }
            setEpisodeTitle(playingProgram.getEpisodeTitle());
            setInternalProviderData(playingProgram.getInternalProviderData());
            setLongDescription(playingProgram.getLongDescription());
            setPosterArtUri(playingProgram.getPosterArtUri());
            setSearchable(playingProgram.isSearchable());
            if (playingProgram.getSeasonNumber() != null) {
                setSeasonDisplayNumber(playingProgram.getSeasonNumber(),
                        Integer.parseInt(playingProgram.getSeasonNumber()));
            }
            setSeasonTitle(playingProgram.getSeasonTitle());
            setShortDescription(playingProgram.getDescription());
            setStartTimeUtcMillis(playingProgram.getStartTimeUtcMillis());
            setEndTimeUtcMillis(playingProgram.getEndTimeUtcMillis());
            setThumbnailUri(playingProgram.getThumbnailUri());
            setTitle(playingProgram.getTitle());
            setVideoHeight(playingProgram.getVideoHeight());
            setVideoWidth(playingProgram.getVideoWidth());
        }

        /**
         * Sets the available audio languages for this program as a comma-separated String.
         *
         * @param audioLanguages The value of
         * {@link TvContract.RecordedPrograms#COLUMN_AUDIO_LANGUAGE} for the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setAudioLanguages(String audioLanguages) {
            return this;
        }

        /**
         * Sets the broadcast-specified genres of the RecordedProgram.
         *
         * @param genres Array of genres that apply to the RecordedProgram based on the broadcast
         * standard which will be flattened to a String to store in a database.
         * @return This Builder object to allow for chaining of calls to builder methods.
         * @see TvContract.RecordedPrograms#COLUMN_BROADCAST_GENRE
         */
        public Builder setBroadcastGenres(String[] genres) {
            return this;
        }

        /**
         * Sets the genres of the RecordedProgram.
         *
         * @param genres An array of {@link TvContract.Programs.Genres} that apply to the
         * RecordedProgram which will be flattened to a String to store in a database.
         * @return This Builder object to allow for chaining of calls to builder methods.
         * @see TvContract.RecordedPrograms#COLUMN_CANONICAL_GENRE
         */
        public Builder setCanonicalGenres(String[] genres) {
            return this;
        }

        /**
         * Sets the ID of the {@link com.droidlogic.dtvkit.companionlibrary.model.Channel} that contains this RecordedProgram.
         *
         * @param channelId The value of {@link TvContract.RecordedPrograms#COLUMN_CHANNEL_ID for
         * the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setChannelId(long channelId) {
            mRecordedProgram.mChannelId = channelId;
            return this;
        }

        /**
         * Sets the content ratings for this RecordedProgram.
         *
         * @param contentRatings An array of {@link TvContentRating} that apply to this
         * RecordedProgram which will be flattened to a String to store in a database.
         * @return This Builder object to allow for chaining of calls to builder methods.
         * @see TvContract.RecordedPrograms#COLUMN_CONTENT_RATING
         */
        public Builder setContentRatings(TvContentRating[] contentRatings) {
            return this;
        }

        /**
         * Sets the time when this program is going to end in milliseconds since the epoch.
         *
         * @param endTimeUtcMillis The value of
         * {@link TvContract.RecordedPrograms#COLUMN_END_TIME_UTC_MILLIS} for the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setEndTimeUtcMillis(long endTimeUtcMillis) {
            mRecordedProgram.mEndTimeUtcMillis = endTimeUtcMillis;
            return this;
        }

        /**
         * Sets the episode number in a season for this episode for a series.
         *
         * @param episodeDisplayNumber The value of
         * {@link TvContract.RecordedPrograms#COLUMN_EPISODE_DISPLAY_NUMBER} for the program.
         * @param episodeNumber An integer value which will be used for API Level 23 and below.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setEpisodeDisplayNumber(String episodeDisplayNumber, int episodeNumber) {
            return this;
        }

        /**
         * Sets the title of this particular episode for a series.
         *
         * @param episodeTitle The value of {@link TvContract.Programs#COLUMN_EPISODE_TITLE} for the
         * RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setEpisodeTitle(String episodeTitle) {
            return this;
        }

        public Builder setId(long id) {
            mRecordedProgram.mId = id;
            return this;
        }

        /**
         *
         * @param inputId The value of {@link TvContract.RecordedPrograms#COLUMN_INPUT_ID} for the
         * RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setInputId(String inputId) {
            mRecordedProgram.mInputId = inputId;
            return this;
        }

        /**
         * Sets the internal provider data for the RecordedProgram as raw bytes.
         *
         * @param data The value of
         * {@link TvContract.RecordedPrograms#COLUMN_INTERNAL_PROVIDER_DATA} for the
         * RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setInternalProviderData(byte[] data) {
            mRecordedProgram.mInternalProviderData = data;
            return this;
        }

        /**
         * Sets the internal provider data for the RecordedProgram.
         *
         * @param internalProviderData The value of
         * {@link TvContract.RecordedPrograms#COLUMN_INTERNAL_PROVIDER_DATA} for the
         * RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setInternalProviderData(InternalProviderData internalProviderData) {
            if (internalProviderData != null) {
                mRecordedProgram.mInternalProviderData = internalProviderData.toString().getBytes();
            }
            return this;
        }

        /**
         * Sets a longer description of a RecordedProgram if one exists.
         *
         * @param longDescription The value of
         * {@link TvContract.RecordedPrograms#COLUMN_LONG_DESCRIPTION} for the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setLongDescription(String longDescription) {
            return this;
        }

        /**
         * Sets the large poster art of the RecordedProgram.
         *
         * @param posterArtUri The value of {@link TvContract.RecordedPrograms#COLUMN_POSTER_ART_URI}
         * for the program.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setPosterArtUri(String posterArtUri) {
            return this;
        }

        /**
         * Sets the storage size of this RecordedProgram.
         *
         * @param bytes The value of {@link TvContract.RecordedPrograms#COLUMN_RECORDING_DATA_BYTES}
         * for the program.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setRecordingDataBytes(long bytes) {
            mRecordedProgram.mRecordingDataBytes = bytes;
            return this;
        }

        /**
         * Sets the source location of this RecordedProgram.
         *
         * @param uri The value of {@link TvContract.RecordedPrograms#COLUMN_RECORDING_DATA_URI} for
         * the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setRecordingDataUri(String uri) {
            mRecordedProgram.mRecordingDataUri = uri;
            return this;
        }

        /**
         * Sets the video duration of this RecordedProgram, which may not be equal to the difference
         * in the start and end times in the case that the user manually stops recording early.
         *
         * @param duration The value of
         * {@link TvContract.RecordedPrograms#COLUMN_RECORDING_DURATION_MILLIS} for the
         * RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setRecordingDurationMillis(long duration) {
            mRecordedProgram.mRecordingDurationMillis = duration;
            return this;
        }

        /**
         * Sets whether this RecordedProgram can be searched for in other applications.
         *
         * @param searchable The value of {@link TvContract.RecordedPrograms#COLUMN_SEARCHABLE}
         * for the program.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setSearchable(boolean searchable) {
            return this;
        }

        /**
         * Sets the season number for this episode for a series.
         *
         * @param seasonDisplayNumber The value of
         * {@link TvContract.RecordedPrograms#COLUMN_SEASON_DISPLAY_NUMBER} for the RecordedProgram.
         * @param seasonNumber An integer value which will be used for API Level 23 and below.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setSeasonDisplayNumber(String seasonDisplayNumber, int seasonNumber) {
            return this;
        }

        /**
         * Sets a custom name for the season, if applicable.
         *
         * @param seasonTitle The value of {@link TvContract.RecordedPrograms#COLUMN_SEASON_TITLE}
         * for the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setSeasonTitle(String seasonTitle) {
            return this;
        }

        /**
         * Sets a brief description of the RecordedProgram.
         *
         * @param shortDescription The value of
         * {@link TvContract.RecordedPrograms#COLUMN_SHORT_DESCRIPTION} for the program.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setShortDescription(String shortDescription) {
            return this;
        }

        /**
         * Sets the time when the RecordedProgram is going to begin in milliseconds since the epoch.
         *
         * @param startTimeUtcMillis The value of
         * {@link TvContract.RecordedPrograms#COLUMN_START_TIME_UTC_MILLIS} for the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setStartTimeUtcMillis(long startTimeUtcMillis) {
            mRecordedProgram.mStartTimeUtcMillis = startTimeUtcMillis;
            return this;
        }

        /**
         * Sets a small thumbnail of the RecordedProgram.
         *
         * @param thumbnailUri The value of {@link TvContract.RecordedPrograms#COLUMN_THUMBNAIL_URI}
         * for the program.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setThumbnailUri(String thumbnailUri) {
            return this;
        }

        /**
         * Sets the title of this RecordedProgram. For a series, this is the series title.
         *
         * @param title The value of {@link TvContract.RecordedPrograms#COLUMN_TITLE} for the
         * RecordedPrograms.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setTitle(String title) {
            mRecordedProgram.mTitle = title;
            return this;
        }

        /**
         * Sets the video height of the RecordedProgram.
         *
         * @param videoHeight The value of {@link TvContract.RecordedPrograms#COLUMN_VIDEO_HEIGHT}
         * for the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setVideoHeight(int videoHeight) {
            return this;
        }

        /**
         * Sets the video width of the RecordedProgram.
         *
         * @param videoWidth The value of {@link TvContract.RecordedPrograms#COLUMN_VIDEO_WIDTH} for
         * the RecordedProgram.
         * @return This Builder object to allow for chaining of calls to builder methods.
         */
        public Builder setVideoWidth(int videoWidth) {
            return this;
        }

        /**
         * @return A new Program with values supplied by the Builder.
         */
        public RecordedProgram build() {
            return mRecordedProgram;
        }
    }
}
