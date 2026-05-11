/*
 * Copyright (c) 2014 Amlogic, Inc. All rights reserved.
 *
 * This source code is subject to the terms and conditions defined in the
 * file 'LICENSE' which is part of this source code package.
 *
 * Description: JAVA file
 */

package org.dtvkit.inputsource.caption;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.CaptioningManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Created by daniel on 16/10/2017.
 */
public class CcImplement {
    public final String TAG = "CcImplement";
    private static final int EDGE_SIZE_PERCENT = 15;
    CaptionScreen caption_screen;
    CcSetting cc_setting;
    PorterDuffXfermode porter_src;
    PorterDuffXfermode porter_add;
    PorterDuffXfermode porter_clear;
    PorterDuffXfermode porter_screen;
    private final Paint window_paint;
    private final Paint shadow_paint;
    private final Path path1;
    private final Path path2;
    private final Context context;
    boolean use_default = false;

    private Typeface mono_sans_serif_tf;
    private Typeface mono_sans_serif_it_tf;
    private Typeface serif_tf;
    private Typeface serif_it_tf;
    private Typeface casual_tf;
    private Typeface casual_it_tf;
    private Typeface cursive_tf;
    private Typeface cursive_it_tf;
    private Typeface small_capital_tf;
    private Typeface small_capital_it_tf;
    private Typeface prop_sans_tf;
    private Typeface prop_sans_it_tf;
    private Typeface mono_serif_tf;
    private Typeface mono_serif_it_tf;

    public enum CcFlashType {
        NORMAL,
        FOREGROUND,
        BACKGROUND,
    }

    CcImplement(Context context, CcSubtitleFonts cf) {
        /* TODO: how to fetch this setting? No trigger in tv input now */
        this.context = context;
        cc_setting = new CcSetting();
        caption_screen = new CaptionScreen();
        window_paint = new Paint();
        shadow_paint = new Paint();
        path1 = new Path();
        path2 = new Path();

        porter_add = new PorterDuffXfermode(PorterDuff.Mode.ADD);
        porter_clear = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
        porter_src = new PorterDuffXfermode(PorterDuff.Mode.SRC);
        porter_screen = new PorterDuffXfermode(PorterDuff.Mode.SCREEN);

        if (cf != null) {
            mono_sans_serif_tf = cf.mono_sans_serif_tf;
            mono_sans_serif_it_tf = cf.mono_sans_serif_it_tf;
            casual_tf = cf.casual_tf;
            casual_it_tf = cf.casual_it_tf;
            prop_sans_tf = cf.prop_sans_tf;
            prop_sans_it_tf = cf.prop_sans_it_tf;
            small_capital_tf = cf.small_capital_tf;
            small_capital_it_tf = cf.small_capital_it_tf;
            cursive_tf = cf.cursive_tf;
            cursive_it_tf = cf.cursive_it_tf;
            serif_tf = cf.serif_tf;
            serif_it_tf = cf.serif_it_tf;
            mono_serif_tf = cf.mono_serif_tf;
            mono_serif_it_tf = cf.mono_serif_it_tf;
        }
    }

    private void cc_log(String log) {
        if (android.util.Log.isLoggable(TAG, android.util.Log.DEBUG)) {
            android.util.Log.d(TAG, log);
        }
    }

    boolean isStyle_use_broadcast()
    {
        return use_default;
    }

    private int convertCcColor(int CcColor, int alpha) {
        int convert_color;
        convert_color = (CcColor & 0x3) * 85 |
                (((CcColor & 0xc) >> 2) * 85) << 8 |
                (((CcColor & 0x30) >> 4) * 85) << 16 |
                alpha << 24;
        return convert_color;
    }

    private int convertCcColor(int CcColor) {
        return convertCcColor(CcColor, 0xff);
    }

    private Typeface getTypefaceFromString(String font_face, boolean italics) {
        Typeface convert_face;
        if (font_face == null) {
            if (italics)
                return mono_sans_serif_it_tf;
            else
                return mono_sans_serif_tf;
        }

        String font_face_no_caps = font_face.toLowerCase();
        switch (font_face_no_caps) {
            case "default":
            case "sans-serif-monospace":
            case "droid sans mono":
            case "mono_sans":
            case "source code pro": {
                if (italics)
                    convert_face = mono_sans_serif_it_tf;
                else
                    convert_face = mono_sans_serif_tf;
                break;
            }
            case "serif-monospace":
            case "mono_serif": {
                if (italics)
                    convert_face = mono_serif_it_tf;
                else
                    convert_face = mono_serif_tf;
                break;
            }
            case "sans-serif":
            case "sans-serif-condensed":
            case "prop_serif":
            case "prop_sans":
            case "amazon ember": {
                if (italics)
                    convert_face = prop_sans_it_tf;
                else
                    convert_face = prop_sans_tf;
                break;
            }
            case "serif":
            case "bookerly": {
                if (italics)
                    convert_face = serif_it_tf;
                else
                    convert_face = serif_tf;
                break;
            }
            case "casual":
            case "motoyalmaru": {
                if (italics)
                    convert_face = casual_it_tf;
                else
                    convert_face = casual_tf;
                break;
            }
            case "cursive":
            case "dancing script": {
                if (italics)
                    convert_face = cursive_it_tf;
                else
                    convert_face = cursive_tf;
                break;
            }
            case "small_caps":
            case "small-capitals":
            case "bookerly with code to transform text into caps": {
                if (italics)
                    convert_face = small_capital_it_tf;
                else
                    convert_face = small_capital_tf;
                break;
            }
            default: {
                if (italics)
                    return mono_sans_serif_it_tf;
                else
                    return mono_sans_serif_tf;
            }
        }
        return convert_face;
    }

    public class CaptionScreen {
        final double safe_title_w_percent = 0.80;
        final double safe_title_h_percent = 0.80;
        final int cc_row_count = 15;
        final int cc_col_count = 32;
        int width;
        int height;
        double safe_title_left;
        double safe_title_right;
        double safe_title_top;
        double safe_title_bottom;
        double safe_title_width;
        double safe_title_height;
        int video_left;
        int video_right;
        int video_top;
        int video_bottom;
        int video_height;
        int video_width;
        int video_height_origin;
        int video_width_origin;
        double video_h_v_rate_on_screen = 1.78; //ratio 16:9
        int video_h_v_rate_origin;
        double h_v_rate;
        double screen_left;
        double screen_right;
        int anchor_vertical;
        int anchor_horizon;
        double anchor_vertical_density;
        double anchor_horizon_density;
        double max_font_height;
        double max_font_width;
        double max_font_size;
        double fixed_char_width;
        float window_border_width;

        void updateCaptionScreen(int w, int h) {
            width = w;
            height = h;
            h_v_rate = (double) width / (double) height;
            updateLayout();
        }

        //Must called before calling updateCaptionScreen
        void updateVideoPosition(String ratio, String video_status) {
            try {
                String hs_str = video_status.split("VPP_hsc_startp 0x")[1].split("\\.")[0];
                String he_str = video_status.split("VPP_hsc_endp 0x")[1].split("\\.")[0];
                String vs_str = video_status.split("VPP_vsc_startp 0x")[1].split("\\.")[0];
                String ve_str = video_status.split("VPP_vsc_endp 0x")[1].split("\\.")[0];

                String vw_str = video_status.split("video_input_w ")[1].split("\\.")[0];
                String vh_str = video_status.split("video_input_h ")[1].split("\\.")[0];

                video_height_origin = Integer.parseInt(vh_str);
                video_width_origin = Integer.parseInt(vw_str);
                cc_log("position video origin  w:" + video_width_origin + ",h: " + video_height_origin);

                video_left = Integer.valueOf(hs_str, 16);
                video_right = Integer.valueOf(he_str, 16);
                video_top = Integer.valueOf(vs_str, 16);
                video_bottom = Integer.valueOf(ve_str, 16);
                video_height = video_bottom - video_top;
                video_width = video_right - video_left;

                video_h_v_rate_on_screen = (double) (video_right - video_left) / (double) (video_bottom - video_top);
                cc_log("position: " + video_left + " " + video_right + " " + video_top + " " + video_bottom + " " + video_h_v_rate_on_screen);
            } catch (Exception e) {
                cc_log("position exception " + e);
            }
            try {
                video_h_v_rate_origin = Integer.valueOf(ratio.split("0x")[1], 16);
//                Log.d(TAG, "ratio: " + video_h_v_rate_origin);
            } catch (Exception e) {
                //0x90 means 16:9 a fallback value
                video_h_v_rate_origin = 0x90;
                cc_log("ratio exception " + e);
            }
        }
        private double originalAspectRatio() {
            return video_height_origin > 0 ? ((double)video_width_origin / (double)video_height_origin) : 0;
        }

        void updateLayout() {
            //Safe title must be calculated using video width and height.
            safe_title_height = height * safe_title_h_percent;
            if (video_h_v_rate_on_screen > 1.7)
                safe_title_width = width * safe_title_w_percent;
            else
                safe_title_width = (double) (width * 12) / 16 * safe_title_w_percent;

            //Font height is relative with safe title height, but now ratio of width and height can not be changed.
            max_font_height = (int)(safe_title_height / cc_row_count);
            if (video_h_v_rate_on_screen > 1.7 && (originalAspectRatio() > 1.7)) //it means more than 16:9
                max_font_width = max_font_height * 0.8;
            else
                max_font_width = max_font_height * 0.6;

            max_font_size = max_font_height;

            fixed_char_width = safe_title_width / cc_col_count;

            anchor_horizon = (width * 9 < height * 16) ? 160 : 210; //16:9 or 4:3
            anchor_vertical = 75;

            //This is used for calculate coordinate in non-relative anchor mode
            anchor_horizon_density = safe_title_width / anchor_horizon;
            anchor_vertical_density = safe_title_height / anchor_vertical;

            window_border_width = (float) (max_font_height / 6);
            safe_title_left = (width - safe_title_width) / 2;
            safe_title_right = safe_title_left + safe_title_width;
            safe_title_top = (height - safe_title_height) / 2;
            safe_title_bottom = safe_title_top + safe_title_height;
            screen_left = caption_screen.getWindowLeftTopX(true, 0, 0, 0);
            screen_right = caption_screen.getWindowLeftTopY(true, 0, 0, 0);
        }

        double getWindowLeftTopX(boolean anchor_relative, int anchor_h, int anchor_point, double row_length)
        {
            double offset;
            /* Get anchor coordinate x */
            if (!anchor_relative)
                /* anchor_h is horizontal steps */
                offset = safe_title_width * anchor_h / anchor_horizon + safe_title_left;
            else
                /* anchor_h is percentage */
                offset = safe_title_width * anchor_h / 100 + safe_title_left;
            switch (anchor_point)
            {
                case 0:
                case 3:
                case 6:
                    return offset;
                case 1:
                case 4:
                case 7:
                    return offset - row_length/2;
                case 2:
                case 5:
                case 8:
                    return offset - row_length + anchor_horizon_density;
                default:
                    return -1;
            }
        }

        double getWindowLeftTopY(boolean anchor_relative, int anchor_v, int anchor_point, int row_count) {
            double offset;
            double position;

            if (!anchor_relative)
                /* anchor_v is vertical steps */
                offset = safe_title_height * anchor_v / anchor_vertical + safe_title_top;
            else
                /* anchor_v is percentage */
                offset = safe_title_height * anchor_v / 100 + safe_title_top;

            switch (anchor_point) {
                case 0:
                case 1:
                case 2:
                    position = offset;
                    break;
                case 3:
                case 4:
                case 5:
                    position = offset - (row_count * max_font_height) / 2;
                    break;
                case 6:
                case 7:
                case 8:
                    position = offset - row_count * max_font_height + anchor_vertical_density;
                    break;
                default:
                    position = safe_title_top - row_count * max_font_height;
                    break;
            }

            if ((position) < safe_title_top)
                position = safe_title_top;
            else if ((position + row_count * max_font_height) > safe_title_bottom)
                position = safe_title_bottom - row_count * max_font_height;
            return position;
        }
    }

    static class CcSetting {
        final Object lock;
        Locale cc_locale;
        float font_scale;
        boolean is_enabled;
        Typeface type_face;
        boolean has_background_color;
        boolean has_edge_color;
        boolean has_edge_type;
        boolean has_foreground_color;
        boolean has_window_color;
        int foreground_color;
        int foreground_opacity;
        int window_color;
        int window_opacity;
        int background_color;
        int background_opacity;
        int edge_color;
        int edge_type;
        int stroke_width;

        CcFlashType user_flash_type = CcFlashType.NORMAL;
        boolean background_flashing;
        boolean foreground_flashing;

        CcSetting() {
            lock = new Object();
        }

        void UpdateCcSetting(CaptioningManager cm) {
            synchronized (lock) {
                if (cm != null) {
                    CaptioningManager.CaptionStyle cs = cm.getUserStyle();
                    cc_locale = cm.getLocale();
                    font_scale = cm.getFontScale();
                    is_enabled = cm.isEnabled();
                    stroke_width = 0;
                    type_face = cs.getTypeface();
                    has_background_color = cs.hasBackgroundColor();
                    has_edge_color = cs.hasEdgeColor();
                    has_edge_type = cs.hasEdgeType();
                    has_foreground_color = cs.hasForegroundColor();
                    has_window_color = cs.hasWindowColor();
                    foreground_color = cs.foregroundColor;
                    foreground_opacity = foreground_color >>> 24;
                    window_color = cs.windowColor;
                    window_opacity = window_color >>> 24;
                    background_color = cs.backgroundColor;
                    background_opacity = background_color >>> 24;
                    edge_color = cs.edgeColor;
                    edge_type = cs.edgeType;
                }
            }
            // dump();
        }

        boolean isDefaultSetting()
        {
            return cc_locale == null &&
                    font_scale == 1.0 &&
                    type_face == null &&
                    has_background_color &&
                    has_edge_color &&
                    has_edge_type &&
                    has_foreground_color &&
                    has_window_color &&
                    foreground_color == 0xffffffff &&
                    window_color == 0xff &&
                    background_color == 0xff000000 &&
                    edge_color == 0xff000000 &&
                    edge_type == 0;
        }

    }

    public class CaptionWindow {
        final int windows_sizes = 8;
        JSONObject ccObj = null;
        JSONArray windowArr = null;
        String ccVersion;
        int windows_count;
        Window[] windows;
        boolean init_flag;
        boolean style_use_broadcast;
        String ratio;
        String screen_mode;
        String video_status;
        String mWindowJson;
        ViewGroup mParent;

        CaptionWindow(Context context, ViewGroup parent) {
            windows = new Window[windows_sizes];
            mParent = parent;
            for (int i = 0; i < windows_sizes; i++)
                windows[i] = new Window(context, parent);
        }

        public void updateVisible(boolean value, ViewGroup parent) {
            if (!value)
                init_flag = false;
            for (int i = 0; i < windows_sizes; i++)
                windows[i].updateVisible(value, parent);
        }

        void UpdatePositioning(String in_ratio, String in_screen_mode, String in_video_status) {
            ratio = in_ratio;
            screen_mode = in_screen_mode;
            video_status = in_video_status;
            cc_log("UpdateWindowPosition ratio: " + in_ratio + " screen_mode: " +
                    in_screen_mode + " " + "video_status: " + in_video_status);
        }

        ViewGroup getViewParent() {
            return mParent;
        }

        void updateParent(ViewGroup parent) {
            parent.removeAllViews();
            mParent = parent;
        }

        void updateCaptionWindow(String jsonStr) {
            int n = 0;
            cc_log("jsonStr: " + jsonStr);
            caption_screen.updateVideoPosition(ratio, video_status);
            caption_screen.updateLayout();
            mWindowJson = jsonStr;
            init_flag = false;
            try {
                if (!TextUtils.isEmpty(jsonStr)) {
                    ccObj = new JSONObject(jsonStr);
                } else {
                    if (mParent != null ) {
                        mParent.removeAllViews();
                    }
                    init_flag = false;
                    return;
                }

                ccVersion = ccObj.getString("type");
                if (ccVersion.matches("cea608")) {
                    windowArr = ccObj.getJSONArray("windows");
                    windows_count = windowArr.length();
                    if (windows_count > windows_sizes) {
                        n = windows_sizes;
                        cc_log("cea608 windows_count[" + windows_count + "] > windows_sizes[" + windows_sizes + "] ");
                    } else {
                        n = windows_count;
                    }
                    if (n > 0) {
                        for (int i = 0; i < n; i++) {
                            windows[i].updateWindow(windowArr.getJSONObject(i), i);

                        }
                        for (int i = n; i < windows_sizes; i++)
                            windows[i].clearTextView();
                    }
                } else if (ccVersion.matches("cea708")) {
                    windowArr = ccObj.getJSONArray("windows");
                    windows_count = windowArr.length();
                    if (windows_count > windows_sizes) {
                        n = windows_sizes;
                        cc_log("cea708 windows_count[" + windows_count + "] > windows_sizes[" + windows_sizes + "] ");
                    } else {
                        n = windows_count;
                    }
                    cc_log("ccType 708" + " window number: " + windows_count);
                    if (n > 0) {
                        for (int i = 0; i < n; i++) {
                            windows[i].updateWindow(windowArr.getJSONObject(i), i);
                        }
                        for (int i = n; i < windows_sizes; i++) {
                            windows[i].clearTextView();
                        }
                    }
                } else {
                    init_flag = false;
                    cc_log("ccType unknown");
                    return;
                }

                if (n == 0 && mParent != null) {
                    mParent.removeAllViews();
                    init_flag = false;
                    return;
                }
            } catch (JSONException e) {
                if (n == 0 && mParent != null ) {
                    mParent.removeAllViews();
                }
                cc_log("Window init failed, exception: " + e);
                init_flag = false;
                return;
            }
            init_flag = true;
        }

        void draw(Canvas canvas) {
            int n;

            /* Windows come in rising queue,
             * so we need to revert the draw sequence */
            if (!init_flag) {
                //Log.e(TAG, "Init failed, skip draw");
                return;
            }
            if (windows_count > windows_sizes) {
                n = windows_sizes;
                cc_log("draw windows_count[" + windows_count + "] > windows_sizes[" + windows_sizes + "] ");
            } else {
                n = windows_count;
            }
            for (int i = n - 1; i >= 0; i--) {
                windows[i].draw(canvas);
            }
        }

        public class Window {
            final double window_edge_rate = 0.15;
            final int rows_sizes = 16;
            int anchor_point;
            int anchor_v;
            int anchor_h;
            boolean anchor_relative;
            int row_count;
            int col_count;
            boolean row_lock;
            boolean column_lock;
            String justify;
            String print_direction;
            String scroll_direction;
            boolean wordwrap;
            int effect_speed;
            String fill_opacity;
            int fill_color;
            String border_type;
            int border_color;
            double size_window_depend;
            String display_effect;
            String effect_direction;
            String effect_status;
            int effect_percent;
            double window_edge_width;
            double window_width;
            double window_left_most;
            double window_start_x;
            double window_start_y;
            double window_left;
            int fontScale;
            double window_top;
            double window_bottom;
            double window_right;
            double row_length;
            int heart_beat;
            double window_max_font_size;
            JSONArray json_rows;
            int fill_opacity_int;
            Rows[] rows;
            ScrollTextView mTextView;
            ViewGroup mParent;
            SpannableStringBuilder contents;
            List<SpannableStringBuilder> tempContent;
            List<SpannableStringBuilder> bufferedContent;
            JSONObject mLastJson;
            boolean rollUp = false;
            int currRow = -1;
            boolean mRollUpCount = false;

            Window(Context context, ViewGroup group) {
                mParent = group;
                contents = new SpannableStringBuilder();
                tempContent = new ArrayList<>();
                bufferedContent = new ArrayList<>();
                rows = new Rows[rows_sizes];
                mTextView = new ScrollTextView(context);
                for (int i = 0; i < rows_sizes; i++)
                    rows[i] = new Rows();
            }

            public void updateVisible(boolean value, ViewGroup newParent) {
                if (mParent != newParent) {
                    cc_log("update Visible " + newParent + "&&" + mParent);
                    mParent.removeView(mTextView);
                    mParent = newParent;
                    return;
                }
                if (!value) {
                    clearTextView();
                }
            }

            public void clearTextView() {
                mRollUpCount = false;
                mTextView.setVisibility(View.INVISIBLE);
                mTextView.setTop(0);
                mTextView.setRight(0);
                mTextView.setLeft(0);
                mTextView.setBottom(0);
                if (mParent != null && mTextView.isAttachedToWindow()) {
                    mParent.removeView(mTextView);
                }
            }

            void windowReset() {
                fontScale = 100;
                row_count = 0;
                col_count = 0;
                effect_percent = 0;
                window_edge_width = 0;
                window_width = 0;
                window_left_most = 10000;
                window_start_x = 0;
                window_start_y = 0;
                window_left = 0;
                window_top = 0;
                window_bottom = 0;
                window_right = 0;
                row_length = 0;
                window_max_font_size = 0;
                size_window_depend = 0;
                rollUp = false;
            }

            void updateWindow(JSONObject windowStr, int windowId) {
                if (mLastJson != null && mLastJson.optBoolean("rollup", false)) {
                    try {
                        mLastJson.put("rollup", false);
                    } catch (Exception ignore) {}
                    if (mLastJson.toString().equals(windowStr.toString())) {
                        return;
                    }
                }
                mLastJson = windowStr;
                int n;
                windowReset();
                int mRowsStrPos = -1;
                int mEndStrPos = -1;
                window_edge_width = (float) (caption_screen.max_font_height * window_edge_rate);
                try {
                    anchor_point = windowStr.getInt("anchor_point");
                    anchor_v = windowStr.getInt("anchor_vertical");
                    anchor_h = windowStr.getInt("anchor_horizontal");
                    anchor_relative = windowStr.getBoolean("anchor_relative");
                    row_count = windowStr.getInt("row_count");
                    col_count = windowStr.getInt("column_count");
                    if (ccVersion.matches("cea608") && col_count > 32) {
                        col_count = 32;
                    }
                    row_lock = windowStr.optBoolean("row_lock");
                    column_lock = windowStr.optBoolean("column_lock");
                    justify = windowStr.optString("justify", "left");
                    print_direction = windowStr.optString("print_direction", "left_right");
                    scroll_direction = windowStr.optString("scroll_direction", "");
                    rollUp = windowStr.optBoolean("rollup", false);
                    currRow = windowStr.optInt("curr_row",-1);
                    wordwrap = windowStr.optBoolean("wordwrap");
                    display_effect = windowStr.getString("display_effect");
                    effect_direction = windowStr.optString("effect_direction", "left_right");
                    effect_speed = windowStr.optInt("effect_speed", 0);
                    effect_percent = windowStr.optInt("effect_percent", 100);
                    effect_status = windowStr.optString("effect_status", null);
                    heart_beat = windowStr.optInt("heart_beat",0);
                    fill_opacity = windowStr.optString("fill_opacity", "solid");
                    fill_color = windowStr.optInt("fill_color", 0);
                    border_type = windowStr.optString("border_type", "none");
                    border_color = windowStr.optInt("border_color", 0);
                } catch (Exception e) {
                    cc_log("window property exception " + e);
                    init_flag = false;
                }

                int fade_opacity = 0xff;
                if (display_effect.equalsIgnoreCase("fade")) {
                    fade_opacity = (100 - effect_percent) * 255/100;
                }
                if (fill_opacity.equalsIgnoreCase("solid")) {
                    fill_opacity_int = fade_opacity;
                } else if (fill_opacity.equalsIgnoreCase("transparent")) {
                    fill_opacity_int = 0;
                } else if (fill_opacity.equalsIgnoreCase("translucent")) {
                    fill_opacity_int = 0x80 * fade_opacity / 0xff;
                } else if (fill_opacity.equalsIgnoreCase("flash")) {
                    if (heart_beat == 0)
                        fill_opacity_int = 0;
                    else
                        fill_opacity_int = fade_opacity;
                } else {
                    fill_opacity_int = fade_opacity;
                }
                /* Value from stream need to be converted */
                fill_color = convertCcColor(fill_color);
                border_color = convertCcColor(border_color, fade_opacity);

                if (!style_use_broadcast && ccVersion.matches("cea708") && cc_setting.window_color != 0xff) {
                    fill_opacity_int = cc_setting.window_opacity * fade_opacity / 0xff;
                    fill_color = cc_setting.window_color;
                }
                try {
                    json_rows = windowStr.getJSONArray("rows");
                } catch (Exception e) {
                    cc_log("json fatal exception " + e);
                    init_flag = false;
                }

                if (row_count > json_rows.length())
                    cc_log("window loses " + (row_count - json_rows.length()) + " rows");
                //31 or more means full safe title area
                if (col_count < 31) {
                    window_max_font_size = caption_screen.max_font_width*0.95;
                    window_width = col_count * window_max_font_size;
                } else {
                    window_width = caption_screen.safe_title_width;
                    window_max_font_size = window_width/col_count;
                }
               // caption_screen.max_font_size = window_max_font_size;
                /* ugly repeat */
                if (row_count > rows_sizes) {
                    n = rows_sizes;
                    cc_log("Window row_count[" + row_count + "] > rows_sizes[" + rows_sizes + "] ");
                } else {
                    n = row_count;
                }
                double max_font_size = 0;
                double maxRowSize = window_width;
                for (int i = 0; i < n; i++) {
                    try {
                        cc_log("json_rows " + i + " = " + json_rows.optString(i));
                        rows[i].setWindow(Window.this);
                        rows[i].updateRows(new JSONObject(json_rows.optString(i)), fade_opacity);
                        if (rows[i].row_length_on_paint > maxRowSize) {
                            maxRowSize = rows[i].row_length_on_paint;
                        }
                    } catch (Exception e) {
                        cc_log("json rows construct exception " + e);
                        init_flag = false;
                    }

                    rows[i].row_number_in_window = i;
                    row_length = rows[i].row_length_on_paint;
                    max_font_size = Math.max(max_font_size, rows[i].row_max_font_size);
                    window_left_most = Math.min(rows[i].row_start_x, window_left_most);
                }
                if (maxRowSize > window_width) {
                    double scaleDownSize = window_width/maxRowSize;
                    for (int i=0;i<n;i++) {
                        rows[i].updateRowFontScale(scaleDownSize);
                    }
                }
                for (int i = 0; i < n; i++) {
                    for (int j = 0; rows[i].rowStrArray != null && rows[i].str_count > 0 && j < rows[i].rowStrArray.length; j++) {
                        if (rows[i].rowStrArray[j].data.isEmpty()) {
                            continue;
                        }
                        if (mRowsStrPos < 0) {
                            mRowsStrPos = i;
                        }
                        mEndStrPos = i;
                        break;
                    }
                }

                if (mRowsStrPos == -1) {
                    cc_log("empty Str");
                    mRowsStrPos= mEndStrPos = 0;
                } else {
                    for (int i = 0; i < mRowsStrPos && fill_opacity_int != 0; i++) {
                        tempContent.add(new SpannableStringBuilder("\n"));
                    }
                    for (int i = mRowsStrPos; i <= mEndStrPos; i++) {
                        SpannableStringBuilder row = new SpannableStringBuilder("");
                        for (int j = 0; rows[i].rowStrArray != null && rows[i].str_count > 0 && j < rows[i].rowStrArray.length; j++) {
                            if (rows[i].rowStrArray[j].data.isEmpty()) {
                                continue;
                            }
                            SpannableString rowStr = new SpannableString(rows[i].rowStrArray[j].data);
                            int dateLength = rows[i].rowStrArray[j].data.isEmpty() ? 0 : rows[i].rowStrArray[j].data.length();
                            Spanning span = new Spanning();
                            rowStr.setSpan(span, 0, dateLength, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                            span.setCurrentRowStrID(this, i, j, caption_screen, style_use_broadcast);
                            row.append(rowStr);
                        }
                        SpannableString newline = new SpannableString("\n");
                        newline.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        row.append(newline);
                        tempContent.add(row);
                        rows[i].row_number_in_window = i;
                        row_length = rows[i].row_length_on_paint;
                        window_left_most = Math.min(rows[i].row_start_x, window_left_most);
                    }
                    for (int i = (mEndStrPos + 1); i < n && fill_opacity_int != 0; i++) {
                        tempContent.add(new SpannableStringBuilder("\n"));
                    }
                }
                window_left_most *= size_window_depend;
                window_start_x = caption_screen.getWindowLeftTopX(anchor_relative, anchor_h, anchor_point, window_width);

                window_start_y = caption_screen.getWindowLeftTopY(anchor_relative, anchor_v, anchor_point, row_count);

                if (!mTextView.isAttachedToWindow() && mTextView.getParent() == null) {
                    mParent.addView(mTextView);
                  //  Log.d("AA","attach"+mTextView+" @"+Window.this);
                }
                countWindowPosition(mRowsStrPos, mEndStrPos);
                cc_log("outsize bufferedContent"+bufferedContent+"--"+tempContent+"--");
                if (!tempContent.isEmpty()) {
                    mTextView.setVisibility(View.VISIBLE);
                    int bufferSize = tempContent.size();
                    mTextView.setLines(bufferSize);
                    if ((mTextView.getBottom() - mTextView.getTop()) > caption_screen.max_font_height)
                        mTextView.setLineSpacing((float) caption_screen.max_font_height, 0f);
                    boolean buffered = false;
                    mTextView.timeCount();
                    int direction = scroll_direction.equalsIgnoreCase("bottom_top")?1:-1;
                    //Log.d("CCC","bufferedContent"+bufferedContent+"--"+tempContent+"currRow"+currRow+"bufferedContent"+bufferedContent+"buffer size"+bufferedContent.size());
                    if (rollUp && currRow > 1 &&  mTextView.getHasBkColor()) {
                        if (bufferedContent.size() == currRow+1 && bufferSize > 0 ) {
                            boolean containsAll = true;
                            for (int i = 0;i < (bufferSize -1) && bufferedContent.size() >= bufferSize;i++ ) {
                                if (!tempContent.get(i).toString().equals(bufferedContent.get(i+1).toString())) {
                                    containsAll = false;
                                    break;
                                }
                            }
                            if (containsAll) {
                                buffered = true;
                                bufferedContent.add(tempContent.get(bufferSize-1));
                                mTextView.startPortScroll((float) (caption_screen.max_font_height)*direction, 200);
                            }
                        } else if (bufferedContent.size() == currRow + 2) {
                            //Log.d("TAG","bufferedContent.get(1)"+bufferedContent.get(1)+" "+tempContent.get(0)+" "+bufferedContent.get(2));
                            if (bufferedContent.get(1).toString().equals(tempContent.get(0).toString())) {
                                //reprint
                                bufferedContent.set((currRow+1),tempContent.get(bufferSize-1));
                                buffered = true;
                            }else  if (bufferedContent.get(2).toString().equals(tempContent.get(0).toString())){
                                bufferedContent.add(tempContent.get(bufferSize-1));
                                bufferedContent.remove(0);
                                buffered = true;
                                mTextView.startPortScroll((float) (caption_screen.max_font_height)*direction, 200);
                            }
                        }
                    }else {
                        mTextView.stopPortScroll();
                    }
                    if (!buffered) {
                        bufferedContent.clear();
                        bufferedContent.addAll(tempContent);
                    }
                    tempContent.clear();
                    contents.clear();
                    for (int i = 0; i < bufferedContent.size(); i++) {
                        cc_log("bufferedContent==" + i + "/" + bufferedContent.size() + "@" + bufferedContent.get(i) + "@");
                        contents.append(bufferedContent.get(i));
                    }
                    mTextView.setText(contents);
                    mTextView.setZ(-1 * windowId);
                } else {
                    if (fill_opacity_int == 0) {
                        mTextView.setVisibility(View.INVISIBLE);
                    }else {
                        mTextView.setVisibility(View.VISIBLE);
                        mTextView.setText(" ");
                    }
                    bufferedContent.clear();
                }
            }

            void onFontSizeChange(int scale) {
                if (row_count == 1) {
                    fontScale = scale;
                }
            }

            void countWindowPosition(int mRowsStrPos, int mEndStrPos) {
                if (ccVersion.equalsIgnoreCase("cea708")) {
                    window_left = window_start_x;
                    window_top = window_start_y;
                    window_right = window_start_x + window_width;
                    window_bottom = window_start_y + caption_screen.max_font_height * row_count;
                }
                /* This is only for 608 text mode, and the window is background */
                else {
                    window_left = window_start_x;
                    window_right = window_start_x + window_width;
                    window_top = window_start_y;
                    window_bottom = window_start_y + caption_screen.safe_title_height;
                }
                if (fill_opacity_int == 0 && mRowsStrPos >= 0 && mEndStrPos >= 0) {
                    window_top = window_top + caption_screen.max_font_height * mRowsStrPos;
                    window_bottom = window_top + (caption_screen.max_font_height * (1 + mEndStrPos));
                }else if (fill_opacity_int != 0 && fontScale != 100) {
                    double hsGap = (100 - fontScale)*(window_bottom - window_top) /200;
                    double wsGap = (100 - fontScale)*(window_right - window_left) /200;
                    window_top = window_top + hsGap;
                    window_bottom  = window_bottom - hsGap;
                    window_left =  window_left + wsGap;
                    window_right = window_right - wsGap;
                }

                double rect_left = 0;
                double rect_right = 0;
                double rect_top = 0;
                double rect_bottom = 0;
                if (ccVersion.equalsIgnoreCase("cea708")&& display_effect.equalsIgnoreCase("wipe")
                    && effect_percent != 0) {
                    Rect clipBorder = mParent.getClipBounds();
                    float border = caption_screen.window_border_width;
                    if (clipBorder == null) {
                        clipBorder = new Rect((int) Math.floor(window_left - border), (int) Math.floor(window_top - border),
                                (int) Math.ceil(window_right + border), (int) Math.ceil(window_bottom + border));
                    }
                    if (effect_direction.equalsIgnoreCase("left_right")) {
                        rect_left =  window_left- border +window_width * effect_percent / 100 ;
                        if (rect_left < clipBorder.left) return;
                        rect_right = window_right + border;
                        rect_top =  window_top - border;
                        rect_bottom = window_bottom + border;
                    } else if (effect_direction.equalsIgnoreCase("right_left")) {
                        rect_left = window_left - border;
                        rect_right = window_right - window_width * effect_percent/ 100 + border;
                        if (rect_right > clipBorder.right) return;
                        rect_top =  window_top- border;
                        rect_bottom = window_bottom + border;
                    } else if (effect_direction.equalsIgnoreCase("top_bottom")) {
                        rect_left =  window_left- border;
                        rect_right = window_right  + border;
                        rect_top = window_top - border + (window_bottom - window_top) * effect_percent / 100;
                        rect_bottom = window_bottom + border;
                        if (rect_top < clipBorder.top) return;
                    } else if (effect_direction.equalsIgnoreCase("bottom_top")) {
                        rect_left =  window_left - border;
                        rect_right = window_right+ border;
                        rect_top =  window_top - border;
                        rect_bottom = window_bottom - (window_bottom - window_top) * effect_percent / 100  + border;
                        cc_log("window_bottom"+effect_percent+":"+(int) Math.floor(window_bottom)+":"+(int) Math.floor((mTextView.getBottom()+border)) );
                        if (rect_bottom > clipBorder.bottom) return;
                    } else {
                        rect_left = 0;
                        rect_bottom = 0;
                        rect_top = 0;
                        rect_right = 0;
                    }
                }
                cc_log("[" + (int) Math.floor(window_left) + "," + (int) Math.floor(window_top) +
                        "," + (int) Math.ceil(window_right) + "," + (int) Math.ceil(window_bottom) +
                        "] color: " + fill_color + "(a=" + fill_opacity_int + ") visible:" + mTextView.getVisibility());
                mTextView.setBkColor(fill_color, fill_opacity_int);
                mTextView.setTop((int) Math.floor(window_top));
                mTextView.setBottom((int) Math.ceil(window_bottom));
                mTextView.setLeft((int) Math.floor(window_left));
                mTextView.setRight((int) Math.ceil(window_right));
                mTextView.requestLayout();

                if (rect_bottom - rect_top > 0 && rect_right - rect_left > 0) {
                    mParent.setClipBounds(new Rect((int) Math.floor(rect_left),(int) Math.floor(rect_top),
                            (int) Math.floor(rect_right),(int) Math.floor(rect_bottom)));
                }else {
                    if (mParent.getClipBounds() != null) {
                        mParent.setClipBounds(null);
                    }
                }


            }
            void draw(Canvas canvas) {
                window_paint.reset();
                /* Draw window */
                if (ccVersion.equalsIgnoreCase("cea708")) {

                    window_paint.setXfermode(porter_src);
                    /* Draw border */
                    /* Draw border color */
                    draw_border(canvas, window_paint, shadow_paint, border_type,
                            (float) window_left, (float) window_top, (float) window_right, (float) window_bottom,
                            border_color);
                    /* Draw window */
                }
                /* This is only for 608 text mode, and the window is background */
                else {
                    window_left = window_start_x;
                    window_right = window_start_x + caption_screen.safe_title_width;
                    window_top = window_start_y;
                    window_bottom = window_start_y + caption_screen.safe_title_height;
                }
                cc_log("window rect [" + window_left + ", " + window_right + ", " + window_top + ", " + window_bottom + "]");
            }

            void draw_border(Canvas canvas, Paint border_paint, Paint shadow_paint, String border_type,
                             float l, float t, float r, float b,
                             int border_color) {
                float gap = caption_screen.window_border_width;
                shadow_paint.setColor(Color.GRAY);
                shadow_paint.setAlpha(0x90);
                if (border_type.equalsIgnoreCase("none") ||
                    fill_opacity.equalsIgnoreCase("transparent") ) {
                    cc_log("border_type none or fill_opacity transparent, skip draw window border");
                    return;
                }
                if (border_type.equalsIgnoreCase("raised") ||
                        border_type.equalsIgnoreCase("depressed")) {

                    float og = (float) (gap * 0.6);
                    border_paint.setStyle(Paint.Style.FILL);
                    path1.reset();
                    path2.reset();

                    // Left top
                    border_paint.setColor(border_color);
                    if (border_type.equalsIgnoreCase("raised")) {
                        //Right
                        path1.moveTo(r - 1, t - 1);
                        path1.lineTo(r + og, t - og);
                        path1.lineTo(r + og, b - og);
                        path1.lineTo(r - 1, b);
                        path1.close();

                        //Left
                        path2.moveTo(l + 1, b);
                        path2.lineTo(l - og, b - og);
                        path2.lineTo(l - og, t - og);
                        path2.lineTo(l + 1, t);
                        path2.close();

                        canvas.drawPath(path1, border_paint);
                        canvas.drawPath(path2, border_paint);
                        //Top
                        canvas.drawRect(l - og, t - og, r + og, t, border_paint);

                    } else if (border_type.equalsIgnoreCase("depressed")) {
                        //Right
                        path1.moveTo(r - 1, t);
                        path1.lineTo(r + og, t + og);
                        path1.lineTo(r + og, b + og);
                        path1.lineTo(r - 1, b);
                        path1.close();

                        //Left
                        path2.moveTo(l + 1, b);
                        path2.lineTo(l - og, b + og);
                        path2.lineTo(l - og, t + og);
                        path2.lineTo(l + 1, t);
                        path2.close();

                        canvas.drawPath(path1, border_paint);
                        canvas.drawPath(path2, border_paint);
                        canvas.drawRect(l - og, b, r + og, b + og, border_paint);
                    }
                }
                if (border_type.equalsIgnoreCase("uniform")) {
                    window_paint.setColor(border_color);
                    canvas.drawRect(l - gap, t - gap, r + gap, b + gap, window_paint);
                }
                if (border_type.equalsIgnoreCase("shadow_left")) {
                    window_paint.setColor(border_color);
                    canvas.drawRect(l - gap, t + gap, r - gap, b + gap, window_paint);
                }
                if (border_type.equalsIgnoreCase("shadow_right")) {
                    window_paint.setColor(border_color);
                    canvas.drawRect(l + gap, t + gap, r + gap, b + gap, window_paint);
                }
                shadow_paint.reset();
                shadow_paint.setXfermode(porter_clear);
                canvas.drawRect((int) Math.floor(l), (int) Math.floor(t), (int) Math.ceil(r), (int) Math.ceil(b), shadow_paint);
                shadow_paint.reset();
            }

            class Rows {
                int str_count;
                int rowStr_sizes;
                RowStr[] rowStrArray;
                JSONArray rowArray;
                /* Row length is sum of each string */
                double row_length_on_paint;
                double row_start_x;
                double row_start_y;
                int row_number_in_window;
                int row_characters_count;
                double prior_str_position_for_draw;
                /* This is for full justification use */
                double character_gap;
                double row_max_font_size;
                private Window mWindow;
                Rows() {
                }
                void onFontSizeChange(int scale) {
                    if (rowStr_sizes == 1 && mWindow != null && rowStrArray != null && rowStrArray.length == 1
                                && rowStrArray[0].data != null  && rowStrArray[0].str_characters_count < 10) {
                        mWindow.onFontSizeChange(scale);
                    }
                }

                void setWindow(Window window) {
                    mWindow = window;
                }
                void updateRows(JSONObject rows, int fade_opacity) {
                    prior_str_position_for_draw = -1;
                    row_characters_count = 0;
                    row_max_font_size = 0;
                    row_length_on_paint = 0;
                    row_start_x = 0;
                    row_start_y = 0;
                    try {
                        rowArray = rows.optJSONArray("content");
                        row_start_x = rows.optInt("row_start");
                        str_count = rowArray.length();
                        int n = 0;
                        if (str_count > 0) {
                            rowStr_sizes = str_count;
                            n = rowStr_sizes;
                            rowStrArray = new RowStr[rowStr_sizes];
                            for (int i = 0; i < rowStr_sizes; i++)
                                rowStrArray[i] = new RowStr(i);
                        }
                        if (n == 0) {
                            rowStrArray = null;
                        }
                        for (int i = 0; i < n; i++) {
                            rowStrArray[i].setRow(Rows.this);
                            rowStrArray[i].updateRowStr(rowArray.getJSONObject(i), fade_opacity);
                            //Every string starts at prior string's tail
                            rowStrArray[i].str_start_x = row_characters_count + row_start_x ;
                            row_characters_count += rowStrArray[i].str_characters_count;
                            rowStrArray[i].pre_str_length = row_length_on_paint;
                            row_length_on_paint += rowStrArray[i].string_length_on_paint;
                            double str_max_font_size = rowStrArray[i].max_single_font_width;
                            row_max_font_size = Math.max(str_max_font_size, row_max_font_size);
                        }
                        character_gap = row_length_on_paint / row_characters_count;
                    } catch (JSONException e) {
                        cc_log("Str exception: " + e);
                        row_length_on_paint = 0;
                        init_flag = false;
                    }
                }
                void updateRowFontScale (double scaleDownSize) {
                    if (row_length_on_paint == 0 || str_count == 0)
                        return;

                    for (int i = 0; rowStrArray != null && i < rowStrArray.length; i++) {
                        rowStrArray[i].font_scale = rowStrArray[i].font_scale * scaleDownSize;
                    }
                }

                class RowStr {
                    /* For parse json use */
                    int rowIndex;
                    boolean italics;
                    boolean underline;
                    int edge_color;
                    int fg_color;
                    int bg_color;
                    String pen_size = "standard";
                    String font_style = "default";
                    String offset = "normal";
                    String edge_type = "none";
                    String fg_opacity = "transparent";
                    String bg_opacity = "transparent";
                    String data = "";
                    double string_length_on_paint;
                    /* TODO: maybe there is more efficient way to do this */
                    double max_single_font_width;
                    double str_start_x;
                    double str_left;
                    double str_top;
                    double str_right;
                    double str_bottom;
                    double font_size;
                    int str_characters_count;
                    double pre_str_length;
                    Paint.FontMetricsInt fontMetrics;
                    /* below is the actual parameters we used */
                    int fg_opacity_int = 0x0;
                    int bg_opacity_int = 0x0;
                    double font_scale;
                    Typeface font_face;
                    double edge_width;
                    boolean use_caption_manager_style;
                    Rows mRow;

                    RowStr(int index) {
                        rowIndex = index;
                    }

                    void setRow(Rows row) {
                        mRow = row;
                    }
                    void updateRowStr(JSONObject rowStr, int fade_opacity) {
                        string_length_on_paint = 0;
                        /* Get parameters from json */
                        {
                            use_caption_manager_style = true;
                            if (cc_setting.font_scale != 1.0 && ccVersion.matches("cea708")) {
                                //To support customer(A) settings and android settings
                                if (cc_setting.font_scale >= 2.0) {
                                    this.font_scale = 0.8;
                                } else if (cc_setting.font_scale >= 1.5 && cc_setting.font_scale < 2.0) {
                                    this.font_scale = 0.7;
                                } else if (cc_setting.font_scale > 1.0 && cc_setting.font_scale < 1.5) {
                                    this.font_scale = 0.65;
                                } else if (cc_setting.font_scale >= 0.75 && cc_setting.font_scale < 1.0) {
                                    this.font_scale = 0.5;
                                } else if (cc_setting.font_scale >= 0.5 && cc_setting.font_scale < 0.75) {
                                    this.font_scale = 0.4;
                                } else if (cc_setting.font_scale < 0.5) {
                                    this.font_scale = 0.3;
                                }
                            } else {
                                pen_size = rowStr.optString("pen_size", "standard");
                                if (pen_size.equalsIgnoreCase("small")) {
                                    this.font_scale = 0.5;
                                    if (mRow != null)
                                        mRow.onFontSizeChange(70);
                                } else if (pen_size.equalsIgnoreCase("large")) {
                                    this.font_scale = 0.8;
                                    if (mRow != null)
                                        mRow.onFontSizeChange(100);
                                } else if (pen_size.equalsIgnoreCase("standard")) {
                                    this.font_scale = 0.65;
                                    if (mRow != null)
                                        mRow.onFontSizeChange(85);
                                } else {
                                    cc_log("Font scale not supported: " + pen_size);
                                    this.font_scale = 0.8;
                                }
                            }

                            font_style = rowStr.optString("font_style", "default");
                            offset = rowStr.optString("offset", "normal");
                            try {
                                italics = rowStr.optBoolean("italics", false);
                                underline = rowStr.optBoolean("underline", false);
                                fg_color = rowStr.optInt("fg_color", 0);
                                fg_opacity = rowStr.optString("fg_opacity", "transparent");
                                bg_color = rowStr.optInt("bg_color", 0);
                                bg_opacity = rowStr.optString("bg_opacity", "transparent");
                                data = rowStr.getString("data");
                            } catch (Exception e) {
                                data = "";
                                cc_log("Row str exception: " + e);
                            }
                            cc_log("data: " + data + ", length" + data.length());
                            edge_type = rowStr.optString("edge_type", "none");
                            edge_color = rowStr.optInt("edge_color", 0);

//                              1. Solid --> opacity = 100
//                              2. Transparent --> opacity = 0
//                              3. Translucent --> opacity = 50
//                              4. flashing
                            if (fg_opacity.equalsIgnoreCase("solid")) {
                                fg_opacity_int = fade_opacity;
                            } else if (fg_opacity.equalsIgnoreCase("transparent")) {
                                fg_opacity_int = 0;
                            } else if (fg_opacity.equalsIgnoreCase("translucent")) {
                                fg_opacity_int = 0x80 * fade_opacity / 0xff;
                            } else {
                                fg_opacity_int = fade_opacity;
                                cc_log("Fg opacity Not supported yet " + fg_opacity);
                            }

                            /* --------------------Background----------------- */
                            if (bg_opacity.equalsIgnoreCase("solid")) {
                                bg_opacity_int = fade_opacity;
                            } else if (bg_opacity.equalsIgnoreCase("transparent")){
                                bg_opacity_int = 0x0;
                            } else if (bg_opacity.equalsIgnoreCase("translucent")){
                                bg_opacity_int = 0x80;
                            } else if (bg_opacity.equalsIgnoreCase("flash")) {
                                if (heart_beat == 0)
                                    bg_opacity_int = 0;
                                else
                                    bg_opacity_int = 0xff;
                            }

                            font_size = caption_screen.max_font_size*0.9;// * font_scale;

                            edge_color = convertCcColor(edge_color);

                            fg_color = convertCcColor(fg_color);
                            bg_color = convertCcColor(bg_color);
                            if (!style_use_broadcast && ccVersion.matches("cea708")) {
                                if (cc_setting.edge_type != 0) {
                                    switch (cc_setting.edge_type)
                                    {
                                        case 1:
                                            /* Uniform is outline */
                                            edge_type = "uniform";
                                            break;
                                        case 2:
                                            edge_type = "shadow_right";
                                            break;
                                        case 3:
                                            edge_type = "raised";
                                            break;
                                        case 4:
                                            edge_type = "depressed";
                                            break;
                                        default:
                                            edge_type = "none";
                                            cc_log("Edge not supported: " + cc_setting.edge_type);
                                    }
                                }
                                if (cc_setting.edge_color != 0xff000000)
                                    edge_color = cc_setting.edge_color;
                                if (cc_setting.foreground_color != 0xffffffff
                                    || cc_setting.background_color != 0xff000000) {
                                    fg_color = cc_setting.foreground_color;
                                    fg_opacity_int = cc_setting.foreground_opacity * fade_opacity / 0xff;
                                    bg_color = cc_setting.background_color;
                                    bg_opacity_int = cc_setting.background_opacity * fade_opacity / 0xff;
                                }
                            }
                            if (cc_setting.user_flash_type != CcFlashType.NORMAL) {
                                if (cc_setting.user_flash_type == CcFlashType.FOREGROUND) {
                                    edge_color = 0;
                                    edge_type = "none";
                                    fg_color = cc_setting.background_color;
                                    fg_opacity_int = cc_setting.background_opacity;
                                } else if (cc_setting.user_flash_type == CcFlashType.BACKGROUND) {
                                    bg_color = 0;
                                    bg_opacity_int = 0;
                                }
                            }
                            setDrawerConfig(data, font_style,
                                    offset,
                                    fg_color, fg_opacity_int,
                                    bg_color, bg_opacity_int,
                                    edge_color, edge_width, edge_type,
                                    italics, underline);
                        }

                        /* Get a largest metric to get the baseline */
                        window_paint.setTextSize((float) caption_screen.max_font_height);
                        fontMetrics = window_paint.getFontMetricsInt();
                        /* Return to normal */
                        window_paint.setTextSize((float) (font_size * font_scale));

                        //Log.e(TAG, "str on paint " + string_length_on_paint + " " + data);
                        edge_width = font_size / EDGE_SIZE_PERCENT;
                        if (size_window_depend == 0)
                            size_window_depend = window_paint.measureText("H");

                        str_characters_count = data.length();
                        if (mRow != null && pen_size.equalsIgnoreCase("small")) {
                                mRow.onFontSizeChange(70);
                        } else if (mRow != null && pen_size.equalsIgnoreCase("large")) {
                                mRow.onFontSizeChange(100);
                        } else if (mRow != null && pen_size.equalsIgnoreCase("standard")) {
                                mRow.onFontSizeChange(85);
                        }
                    }
                    void setDrawerConfig(String data, String font_face,
                                         String offset,
                                         int fg_color, int fg_opacity,
                                         int bg_color, int bg_opacity,
                                         int edge_color, double edge_width, String edge_type,
                                         boolean italics, boolean underline)
                    {
                        this.data = data;
                        /* Convert font scale to a logical range */

                        if (font_face == null)
                            font_face = "not set";
                        /* Typeface handle:
                         * Temporarily leave caption manager's config, although it is lack of some characters
                         * Now, only switch typeface for stream
                         */
                        String cm_font_face_name = Settings.Secure.getString(context.getContentResolver(),
                                    "accessibility_captioning_typeface");
                        if (!TextUtils.isEmpty(cm_font_face_name)) {
                            font_face = cm_font_face_name;
                        }
                        this.font_face = getTypefaceFromString(font_face, italics);

                        this.fg_color = fg_color;
                        this.fg_opacity_int = fg_opacity;
                        this.bg_color = bg_color;
                        this.bg_opacity_int = bg_opacity;
                        this.edge_color = edge_color;
                        this.edge_width = edge_width;
                        this.edge_type = edge_type;
                        this.italics = italics;
                        this.underline = underline;
                        this.offset = offset;
                        window_paint.reset();
                        window_paint.setSubpixelText(true);
                        window_paint.setAntiAlias(true);
                        window_paint.setTypeface(this.font_face);
                        window_paint.setTextSize((float) (this.font_size * this.font_scale));
                        cc_log("(float) (this.font_size * this.font_scale)" + (float) (this.font_size * this.font_scale) + "-" + window_paint.measureText(data));
                        // window_paint.setLetterSpacing((float) 0.05);
                        String measureData = data.replaceAll(" ","H");
                        max_single_font_width = window_paint.measureText("W");
                        string_length_on_paint = window_paint.measureText(measureData);
                        if (ccVersion.matches("cea608") && data.trim().isEmpty() && rowIndex == 0) {
                            //workaround for sarnoff C13SY/C14SY CC1 case, atv CC3 might has little problem
                            string_length_on_paint = data.length() * caption_screen.fixed_char_width;
                        }
                    }

                }

            }
        }
    }
}
