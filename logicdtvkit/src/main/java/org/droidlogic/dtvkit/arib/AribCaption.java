/*
 * Copyright (C) 2025 The Android Open Source Project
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
 */
package org.droidlogic.dtvkit.arib;

import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * ARIB caption data model, mapping to the reported JSON caption structure.
 * <p>
 * Top-level JSON fields: "type", "plane_width", "plane_height", "chars".
 * Note: "swf" (screen writing format) is ignored because reported x/y coordinates
 * are already adjusted for vertical mode and require no further transformation.
 */
public class AribCaption {

    /** JSON: "plane_width" - original canvas width */
    public int planeWidth;

    /** JSON: "plane_height" - original canvas height */
    public int planeHeight;

    /** Character list, corresponds to JSON: "chars" array */
    public List<CharData> chars = new ArrayList<>();

    /**
     * Single character render data, corresponds to each element in the "chars" JSON array.
     */
    public static class CharData {

        /** JSON: "new_line" - line/column break marker (not an actual character) */
        public boolean newLine;

        /** JSON: "x" - character X coordinate on original canvas */
        public int x;

        /** JSON: "y" - character Y coordinate on original canvas */
        public int y;

        /** JSON: "char_width" - original character width */
        public int charWidth;

        /** JSON: "char_height" - original character height */
        public int charHeight;

        /** JSON: "char_horizontal_spacing" - horizontal spacing between characters */
        public int charHorizontalSpacing;

        /** JSON: "char_vertical_spacing" - vertical spacing between characters */
        public int charVerticalSpacing;

        /** JSON: "char_horizontal_scale" - horizontal scale factor */
        public float charHorizontalScale;

        /** JSON: "char_vertical_scale" - vertical scale factor */
        public float charVerticalScale;

        /** JSON: "text_color" - foreground color (rgba/rgb string) */
        public int textColor;

        /** JSON: "back_color" - background color (rgba/rgb string) */
        public int backColor;

        /** JSON: "stroke_color" - stroke/outline color (rgba/rgb string) */
        public int strokeColor;

        /** JSON: "stroke_width" - stroke outline width */
        public int strokeWidth;

        /**
         * JSON: "char_style" - font style bitmask (combinable):
         * bit0=bold(1), bit1=italic(2), bit2=underline(4), bit3=stroke(8)
         */
        public int charStyle;

        /**
         * JSON: "enclosure_style" - border bitmask (combinable):
         * bit0=bottom(1), bit1=right(2), bit2=top(4), bit3=left(8)
         */
        public int enclosureStyle;

        /** JSON: "u8str" - UTF-8 character string */
        public String u8str;

        /** JSON: "char_flash" - flash flag (0=normal, 1=flashing) */
        public int charFlash;

        /** JSON: "char_repeat_display_times" - repeat display count (default 1) */
        public int charRepeatDisplayTimes;

        /**
         * JSON: "section_width" - character cell width.
         * Formula: (char_width + char_horizontal_spacing) * char_horizontal_scale
         */
        public int sectionWidth;

        /**
         * JSON: "section_height" - character cell height.
         * Formula: (char_height + char_vertical_spacing) * char_vertical_scale
         */
        public int sectionHeight;

        /** JSON: "codepoint" - Unicode code point */
        public int codepoint;

        /** JSON: "pua_codepoint" - Private Use Area code point (UCS4), non-zero when defined */
        public int puaCodepoint;

        /** JSON: "drcs_code" - DRCS character code, non-zero means display as "□" */
        public int drcsCode;

        /** Parses a single character from its JSON object. */
        public static CharData fromJson(JSONObject json) throws JSONException {
            CharData data = new CharData();
            if (json.has("new_line")) data.newLine = json.optInt("new_line", -1) >= 0;
            if (json.has("x")) data.x = json.getInt("x");
            if (json.has("y")) data.y = json.getInt("y");
            if (json.has("char_width")) data.charWidth = json.getInt("char_width");
            if (json.has("char_height")) data.charHeight = json.getInt("char_height");
            if (json.has("char_horizontal_spacing")) data.charHorizontalSpacing = json.getInt("char_horizontal_spacing");
            if (json.has("char_vertical_spacing")) data.charVerticalSpacing = json.getInt("char_vertical_spacing");
            if (json.has("char_horizontal_scale")) data.charHorizontalScale = (float) json.getDouble("char_horizontal_scale");
            if (json.has("char_vertical_scale")) data.charVerticalScale = (float) json.getDouble("char_vertical_scale");
            if (json.has("text_color")) data.textColor = parseColor(json.getString("text_color"));
            if (json.has("back_color")) data.backColor = parseColor(json.getString("back_color"));
            if (json.has("stroke_color")) data.strokeColor = parseColor(json.getString("stroke_color"));
            if (json.has("stroke_width")) data.strokeWidth = json.getInt("stroke_width");
            if (json.has("char_style")) data.charStyle = json.getInt("char_style");
            if (json.has("enclosure_style")) data.enclosureStyle = json.getInt("enclosure_style");
            if (json.has("u8str")) data.u8str = json.getString("u8str");
            if (json.has("char_flash")) data.charFlash = json.getInt("char_flash");
            if (json.has("char_repeat_display_times")) data.charRepeatDisplayTimes = json.getInt("char_repeat_display_times");
            if (json.has("section_width")) data.sectionWidth = json.getInt("section_width");
            if (json.has("section_height")) data.sectionHeight = json.getInt("section_height");
            if (json.has("codepoint")) data.codepoint = json.getInt("codepoint");
            if (json.has("pua_codepoint")) data.puaCodepoint = json.getInt("pua_codepoint");
            if (json.has("drcs_code")) data.drcsCode = json.getInt("drcs_code");
            return data;
        }

        /**
         * Parses "rgba(r,g,b,a)" or "rgb(r,g,b)" color string to Android ARGB int.
         * Returns Color.WHITE on parse failure.
         */
        private static int parseColor(String rgbaStr) {
            try {
                String colorStr = rgbaStr.trim();
                if (colorStr.startsWith("rgba(")) {
                    String[] parts = colorStr.substring(5, colorStr.length() - 1).split(",");
                    if (parts.length == 4) {
                        return Color.argb(
                                Integer.parseInt(parts[3].trim()),
                                Integer.parseInt(parts[0].trim()),
                                Integer.parseInt(parts[1].trim()),
                                Integer.parseInt(parts[2].trim()));
                    }
                } else if (colorStr.startsWith("rgb(")) {
                    String[] parts = colorStr.substring(4, colorStr.length() - 1).split(",");
                    if (parts.length == 3) {
                        return Color.rgb(
                                Integer.parseInt(parts[0].trim()),
                                Integer.parseInt(parts[1].trim()),
                                Integer.parseInt(parts[2].trim()));
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return Color.WHITE;
        }

        // char_style bitmask accessors

        public boolean isBold() {
            return (charStyle & 1) != 0;
        }

        public boolean isItalic() {
            return (charStyle & 2) != 0;
        }

        public boolean isUnderline() {
            return (charStyle & 4) != 0;
        }

        public boolean isStroke() {
            return (charStyle & 8) != 0;
        }

        public boolean isFlash() {
            return charFlash == 1;
        }
    }

    /** Parses a complete ARIB caption from its JSON string. */
    public static AribCaption fromJson(String jsonStr) throws JSONException {
        JSONObject json = new JSONObject(jsonStr);
        AribCaption caption = new AribCaption();
        caption.planeWidth = json.optInt("plane_width", 720);
        caption.planeHeight = json.optInt("plane_height", 480);

        if (json.has("chars")) {
            JSONArray charsArray = json.getJSONArray("chars");
            for (int i = 0; i < charsArray.length(); i++) {
                caption.chars.add(CharData.fromJson(charsArray.getJSONObject(i)));
            }
        }
        return caption;
    }
}
