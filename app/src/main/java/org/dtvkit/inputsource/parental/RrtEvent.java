package com.droidlogic.dtvkit.inputsource.parental;

import android.util.Log;
import java.util.List;

public class RrtEvent {
    private static final String TAG = "RrtEvent";
    public boolean rrtEnable;
    public int rrtCount;
    public List<Rrt> rrt;

    public static class Rrt {
        public int rrId;// "rr_id"
        public String rrName;// "rr_name"
        public String majorCn;// "major_cn"
        public int dimsNum;// "dims_num"
        public List<Dimension> dimensions;// "dimensions"

        public static class Dimension {
            public int dimsId;// "dims_id"
            public String dimsName;// "dims_name"
            public int gradScale;// "grad_scale"
            public int valuesNum;// "values_num"
            public List<RatingValue> ratingValues;// "rating_value"

            public void printDimensionInfo() {
                Log.i(TAG, "[DimensionInfo]" +
                    "\n dimsId = " + dimsId +
                    "\n dimsName = " + dimsName +
                    "\n gradScale = " + gradScale +
                    "\n valuesNum = " + valuesNum);
            }

            public static class RatingValue {
                public String abbrevValue;// "abbrev_value"
                public boolean ratingLock;// "rating_lock"
                public String ratingValue;// "rating_value"
                public int rvId;// "rv_id"

                public void printRatingValueInfo() {
                    Log.i(TAG, "[RatingValueInfo]" +
                        "\n abbrevValue = " + abbrevValue +
                        "\n ratingLock = " + ratingLock +
                        "\n ratingValue = " + ratingValue +
                        "\n rvId = " + rvId);
                }
            }
       }

       public void printRrtInfo(){
           Log.i(TAG,"[RrtInfo]" +
               "\n rrId = " + rrId +
               "\n rrName = " + rrName +
               "\n majorCn = " + majorCn +
               "\n dimsNum = " + dimsNum);
       }
    }

    public void printRrtEventInfo(){
        Log.i(TAG,"[RrtEventInfo]"+
            "\n rrtEnable = " + rrtEnable +
            "\n rrtCount = " + rrtCount);
    }

 }


