package org.dtvkit.inputsource.parental;

import android.media.tv.TvContentRating;
import android.text.TextUtils;
import android.util.Log;

import com.droidlogic.dtvkit.inputsource.parental.Rrt5DataBaseManager;
import com.droidlogic.dtvkit.inputsource.parental.RrtEvent;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ContentRatingAtscManager {
    private static final String TAG = "ContentRatingAtscMap";
    private static final List<String> us_tv_rating_list = new ArrayList<>();
    private static final List<String> us_mv_rating_list = new ArrayList<>();
    private static final List<String> ca_en_rating_list = new ArrayList<>();
    private static final List<String> ca_fr_rating_list = new ArrayList<>();
    private static List<int[]> previousRrt5Rating = new ArrayList<>();

    private static final int US_TV = 1;
    private static final int CAN_R = 2;
    private static final int US_MV = 3;


    private static final String US_TV_SYSTEM = "US_TV";
    private static final String US_MV_SYSTEM = "US_MV";
    private static final String US_MPAA_SYSTEM = "US_MPAA";//US_MV alias
    private static final String CA_EN_SYSTEM = "CA_TV_EN";
    private static final String CA_FR_SYSTEM = "CA_TV_FR";

    private static final String DEFAULT_DOMAIN = "com.android.tv";
    private static JSONObject rrt5obj = null;
    private static RrtEvent rrtEvent = null;

    static {
        final String[] us_tv_rating_entries = {
                "US_TV_Y",            //0x01
                "US_TV_Y7",           //0x02
                "US_TV_G",            //0x04
                "US_TV_PG",           //0x08
                "US_TV_14",           //0x10
                "US_TV_MA",           //0x20
                "US_TV_Y7/US_TV_FV",  //0x40
                "US_TV_PG/US_TV_D",   //0x80
                "US_TV_PG/US_TV_L",   //0x100
                "US_TV_PG/US_TV_S",   //0x200
                "US_TV_PG/US_TV_V",   //0x400
                "US_TV_14/US_TV_D",   //0x800
                "US_TV_14/US_TV_L",   //0x1000
                "US_TV_14/US_TV_S",   //0x2000
                "US_TV_14/US_TV_V",   //0x4000
                "US_TV_MA/US_TV_L",   //0x8000
                "US_TV_MA/US_TV_S",   //0x10000
                "US_TV_MA/US_TV_V",   //0x20000
                "US_TV_NR",           //0x40000
        };
        final String[] us_mv_rating_entries = {
                "US_MV_NR", //0x10
                "US_MV_G",  //2
                "US_MV_PG", //3
                "US_MV_PG13", //4
                "US_MV_R",  //5
                "US_MV_NC17", //6
                "US_MV_X",  //7
        };
        final String[] ca_en_rating_entries = {
                "CA_TV_EN_EXEMPT", //0x08
                "CA_TV_EN_C", //0x01
                "CA_TV_EN_C8", //0x02
                "CA_TV_EN_G", //0x03
                "CA_TV_EN_PG", //0x04
                "CA_TV_EN_14", //0x05
                "CA_TV_EN_18", //0x06
        };
        final String[] ca_fr_rating_entries = {
                "CA_TV_FR_E", //0x80
                "CA_TV_FR_G", //0x10
                "CA_TV_FR_8", //0x20
                "CA_TV_FR_13", //0x30
                "CA_TV_FR_16", //0x40
                "CA_TV_FR_18", //0x50
        };
        us_tv_rating_list.addAll(Arrays.asList(us_tv_rating_entries));
        us_mv_rating_list.addAll(Arrays.asList(us_mv_rating_entries));
        ca_en_rating_list.addAll(Arrays.asList(ca_en_rating_entries));
        ca_fr_rating_list.addAll(Arrays.asList(ca_fr_rating_entries));

        if (FeatureUtil.isReferencePlusTv()) {
             us_mv_rating_list.set(0, "US_MV_NOT_RATED");
        }
    }

    public static void updateUserRatingsToDtv(List<TvContentRating> ratingList, Rrt5DataBaseManager rrt5DataBase) {
        Log.i(TAG, "start updateUserRatingsToDtv, ratingList is : " + ratingList);
        int us_tv_rating = 0;
        int us_mv_rating = 0;
        int ca_en_rating = 0;
        int ca_fr_rating = 0;
        boolean en_has_exempt = false;
        boolean fr_has_exempt = false;
        boolean existsInCurrent = false;
        List<int[]> beforeRrt5Rating = new ArrayList<>(previousRrt5Rating);
        //Map<Integer, int[]> rrt5RatingsMap = new HashMap<>();
        Map<String, int[]> maxRatingMap = new HashMap<>();
        List<int[]> currentRrt5Rating = new ArrayList<>();
        List<int[]> tmpRrt5Rating = new ArrayList<>();
        //List<int[]> maxRatings = new ArrayList<>();

        if (rrt5obj == null || rrtEvent == null) {
            rrt5obj = rrt5DataBase.getRrt5Event();
            rrtEvent = rrt5DataBase.parseRrt5signal(rrt5obj);
        }

        for (TvContentRating rating : ratingList) {
            String ratingSystem = rating.getRatingSystem();
            String mainRating = rating.getMainRating();
            List<String> subRatings = rating.getSubRatings();
            Log.i(TAG, "ratingSystem: " + ratingSystem +" mainRating: " + mainRating + " subRatings: " + subRatings);
            if ("US_TV".equals(ratingSystem)) {
                if (subRatings == null) {
                    int index = us_tv_rating_list.indexOf(mainRating);
                    if (index != -1)
                        us_tv_rating |= (1 << index);
                    else {
                        Log.i(TAG, "unknown rating " + rating.flattenToString());
                    }
                } else {
                    for (String sr : subRatings) {
                        String r = mainRating + "/" + sr;
                        int index = us_tv_rating_list.indexOf(r);
                        if (index != -1)
                            us_tv_rating |= (1 << index);
                        else {
                            Log.i(TAG, "unknown rating " + rating.flattenToString());
                        }
                    }
                }
            } else if ("US_MV".equals(ratingSystem)) {
                int index = us_mv_rating_list.indexOf(mainRating);
                if (index != -1) {
                    if (index == 0)
                        us_mv_rating |= 0x10;
                    else {
                        if (us_mv_rating == 0 || (us_mv_rating & 0x07) > (index + 1))
                            us_mv_rating = (us_mv_rating & 0x10) + (index + 1);
                    }
                } else {
                    Log.i(TAG, "unknown rating " + rating.flattenToString());
                }
            } else if ("CA_TV_EN".equals(ratingSystem)) {
                int index = ca_en_rating_list.indexOf(mainRating);
                if (index != -1) {
                    if (index == 0) {
                        en_has_exempt = true;
                    } else {
                        if (ca_en_rating == 0 || (ca_en_rating & 0x07) > index ) {
                            ca_en_rating = (ca_en_rating & 0x08) + index;
                        }
                    }
                } else {
                    Log.i(TAG, "unknown rating " + rating.flattenToString());
                }
            } else if ("CA_TV_FR".equals(ratingSystem)) {
                int index = ca_fr_rating_list.indexOf(mainRating);
                if (index != -1) {
                    if (index == 0) {
                        fr_has_exempt = true;
                    } else {
                        if (ca_fr_rating == 0 || (ca_fr_rating & 0x70) > (index * 16 )) {
                            ca_fr_rating = (ca_fr_rating & 0x80) + (index * 16);
                        }
                    }
                } else {
                    Log.i(TAG, "unknown rating " + rating.flattenToString());
                }
            } else {
                try {
                    int[] rrt5_rating = rrt5DataBase.getRatingInfo(rating);
                    Log.i(TAG, "rrt5_rating: " + Arrays.toString(rrt5_rating));
                    int key = rrt5_rating[1];
                    currentRrt5Rating.add(rrt5_rating);
                    //rrt5RatingsMap.put(key, rrt5_rating);
                    Log.i(TAG, "supported atsc rating " + rating.flattenToString());
                } catch (Exception e) {
                    Log.e(TAG, "Error while setting parental control: ", e);
                }
            }
        }

        //update ratings to dtvkit
        try {
            JSONArray us_tv_args = new JSONArray();
            us_tv_args.put(US_TV);
            us_tv_args.put(us_tv_rating);
            DtvkitGlueClient.getInstance().request("Dtv.setParentalControlRating", us_tv_args);

            JSONArray us_mv_args = new JSONArray();
            us_mv_args.put(us_mv_rating);
            DtvkitGlueClient.getInstance().request("Dtv.setParentalControlMPAA", us_mv_args);

            ca_en_rating = (en_has_exempt ? 0x08 : 0x00) + ca_en_rating;
            ca_fr_rating = (fr_has_exempt ? 0x80 : 0x00) + ca_fr_rating;
            JSONArray ca_rating_args = new JSONArray();
            ca_rating_args.put(CAN_R);
            int ca_rating = ca_fr_rating + ca_en_rating;
            ca_rating_args.put(ca_rating);
            DtvkitGlueClient.getInstance().request("Dtv.setParentalControlRating", ca_rating_args);

            // Identify rrt5 ratings that are not selected and put it to tmpRrt5Rating.
            for (int[] beforeRating : beforeRrt5Rating) {
                existsInCurrent = false;
                for (int[] currentRating : currentRrt5Rating) {
                    if (beforeRating[0] == currentRating[0] && beforeRating[1] == currentRating[1] && beforeRating[2] == currentRating[2]) {
                        existsInCurrent = true;
                        break;
                    }
                }
                if (!existsInCurrent) {
                    tmpRrt5Rating.add(beforeRating);
                }
            }

            // Set the lock value of the selected rating to true and update it to dtvkit.
            for (int[] currentrating : currentRrt5Rating) {
                JSONArray rrt5_event_args = new JSONArray();
                rrt5_event_args.put(currentrating[0]);
                rrt5_event_args.put(currentrating[1]);
                rrt5_event_args.put(currentrating[2]);
                rrt5_event_args.put(true);
                rrt5_event_args.put(currentrating[3]);
                DtvkitGlueClient.getInstance().request("Atsc.setParentalControlDRRT", rrt5_event_args);
            }
            // Set the lock value of the unchecked rating to false and update it to dtvkit.
            for (int[] rating : tmpRrt5Rating) {
                JSONArray rrt5_unlock_event_args = new JSONArray();
                rrt5_unlock_event_args.put(rating[0]);
                rrt5_unlock_event_args.put(rating[1]);
                rrt5_unlock_event_args.put(rating[2]);
                rrt5_unlock_event_args.put(false);
                rrt5_unlock_event_args.put(rating[3]);
                DtvkitGlueClient.getInstance().request("Atsc.setParentalControlDRRT", rrt5_unlock_event_args);
            }
            previousRrt5Rating = new ArrayList<>(currentRrt5Rating);
        } catch (Exception ignore) {}
    }


    public static void updateUserRatingsToAtv(List<TvContentRating> ratingList) {
        Log.i(TAG, "start updateUserRatingsToAtv, ratingList is : " + ratingList);
        int us_tv_rating = 0;
        int us_mv_rating = 0;
        int ca_en_rating = 0;
        int ca_fr_rating = 0;

        boolean en_has_exempt = false;
        boolean fr_has_exempt = false;

        for (TvContentRating rating : ratingList) {
            String ratingSystem = rating.getRatingSystem();
            String mainRating = rating.getMainRating();
            List<String> subRatings = rating.getSubRatings();
            //Log.i(TAG, "ratingSystem: " + ratingSystem +" mainRating: " + mainRating + " subRatings: " + subRatings);
            if ("US_TV".equals(ratingSystem)) {
                if (subRatings == null) {
                    int index = us_tv_rating_list.indexOf(mainRating);
                    if (index != -1)
                        us_tv_rating |= (1 << index);
                    else {
                        Log.i(TAG, "unknown rating " + rating.flattenToString());
                    }
                } else {
                    for (String sr : subRatings) {
                        String r = mainRating + "/" + sr;
                        int index = us_tv_rating_list.indexOf(r);
                        if (index != -1)
                            us_tv_rating |= (1 << index);
                        else {
                            Log.i(TAG, "unknown rating " + rating.flattenToString());
                        }
                    }
                }
            }  else if ("US_MV".equals(ratingSystem)) {
                int index = us_mv_rating_list.indexOf(mainRating);
                if (index != -1) {
                    if (index == 0)
                        us_mv_rating |= 0x10;
                    else {
                        if (us_mv_rating == 0 || (us_mv_rating & 0x07) > (index + 1))
                            us_mv_rating = (us_mv_rating & 0x10) + (index + 1);
                    }
                } else {
                    Log.i(TAG, "unknown rating " + rating.flattenToString());
                }
            } else if ("CA_TV_EN".equals(ratingSystem)) {
                int index = ca_en_rating_list.indexOf(mainRating);
                if (index != -1) {
                    if (index == 0) {
                        en_has_exempt = true;
                    } else {
                        if (ca_en_rating == 0 || (ca_en_rating & 0x07) > index ) {
                            ca_en_rating = (ca_en_rating & 0x08) + index;
                        }
                    }
                } else {
                    Log.i(TAG, "unknown rating " + rating.flattenToString());
                }
            } else if ("CA_TV_FR".equals(ratingSystem)) {
                int index = ca_fr_rating_list.indexOf(mainRating);
                if (index != -1) {
                    if (index == 0) {
                        fr_has_exempt = true;
                    } else {
                        if (ca_fr_rating == 0 || (ca_fr_rating & 0x70) > (index * 16 )) {
                            ca_fr_rating = (ca_fr_rating & 0x80) + (index * 16);
                        }
                    }
                } else {
                    Log.i(TAG, "unknown rating " + rating.flattenToString());
                }
            }
        }

        //update ratings to dtvkit
        try {
            JSONArray us_tv_args = new JSONArray();
            us_tv_args.put(US_TV);
            us_tv_args.put(us_tv_rating);
            DtvkitGlueClient.getInstance().request("AtvPlayer.setParentalControlRating", us_tv_args);

            JSONArray us_mv_args = new JSONArray();
            us_mv_args.put(US_MV);
            us_mv_args.put(us_mv_rating);
            DtvkitGlueClient.getInstance().request("AtvPlayer.setParentalControlRating", us_mv_args);

            ca_en_rating = (en_has_exempt ? 0x08 : 0x00) + ca_en_rating;
            ca_fr_rating = (fr_has_exempt ? 0x80 : 0x00) + ca_fr_rating;
            JSONArray ca_rating_args = new JSONArray();
            ca_rating_args.put(CAN_R);
            int ca_rating = ca_fr_rating + ca_en_rating;
            ca_rating_args.put(ca_rating);
            DtvkitGlueClient.getInstance().request("AtvPlayer.setParentalControlRating", ca_rating_args);
        } catch (Exception ignore) {}
    }

    private static boolean isSubRating(String rating) {
        return (rating != null && rating.contains("/"));
    }

    public static TvContentRating createRating(int region, String system, int value, Rrt5DataBaseManager rrt5DataBase) {
        //Log.i(TAG, "region: " + region + "system: " + system + "value: " + value);
        if (region >= 5) {
            if (!TextUtils.isEmpty(system) && value > 0 ) {
                String rating = rrt5DataBase.getMainRating(system, value);
                return TvContentRating.unflattenFromString(DEFAULT_DOMAIN + "/" +
                       system + "/" + rating);
            } else if (!TextUtils.isEmpty(system) && (value == 0)) {
                return TvContentRating.unflattenFromString(DEFAULT_DOMAIN + "/" +
                       system + "/Not Rated");
            }
            return null;
        } else {
            String rating = null;
            if (!TextUtils.isEmpty(system) && value > 0) {
                switch (system) {
                    case US_TV_SYSTEM: {
                        String mainRating = null;
                        List<String> subRating = new ArrayList<>();
                        for (int i = 0;i < us_tv_rating_list.size(); i++) {
                            if ((value & (1 << i)) > 0) {
                                String temp = us_tv_rating_list.get(i);
                                if (isSubRating(temp)) {
                                    String[] sp = temp.split("/");
                                    if (mainRating == null || TextUtils.equals(mainRating, sp[0])) {
                                        mainRating = sp[0];
                                        subRating.add(sp[1]);
                                    }
                                } else {
                                    if (mainRating == null)
                                        mainRating = temp;
                                    break;
                                }
                            }
                        }
                        if (mainRating != null) {
                            StringBuilder ts = new StringBuilder(mainRating);
                            if (subRating.size() > 0) {
                                for (String s : subRating) {
                                    ts.append("/").append(s);
                                }
                            }
                            rating =ts.toString();
                        }
                        break;
                    }
                    case US_MPAA_SYSTEM:
                    case US_MV_SYSTEM: {
                        if (value == 0x10) {
                            rating = us_mv_rating_list.get(0);
                        } else if ((value - 1) < us_mv_rating_list.size()) {
                            rating = us_mv_rating_list.get(value - 1);
                        }
                        break;
                    }
                    case CA_EN_SYSTEM: {
                        if (value == 0x08) {
                            rating = ca_en_rating_list.get(0);
                        } else if (value < ca_en_rating_list.size()) {
                            rating = ca_en_rating_list.get(value);
                        }
                        break;
                    }
                    case CA_FR_SYSTEM: {
                        for (int i = 0;i < ca_fr_rating_list.size(); i++) {
                            if (value == (1 << i)) {
                                rating = us_tv_rating_list.get(i);
                                break;
                            }
                        }
                        if (value == 0x80) {
                            rating = ca_fr_rating_list.get(0);
                        } else if ((value / 16) < ca_fr_rating_list.size()) {
                            rating = ca_fr_rating_list.get(value/16);
                        }
                        break;
                    }
                }
                if (rating != null) {

                    return TvContentRating.unflattenFromString(DEFAULT_DOMAIN + "/" +
                            system + "/" + rating);
                }
            }
            return null;
        }
    }
}
