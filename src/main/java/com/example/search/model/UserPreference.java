package com.example.search.model;

/** F2 偏好條件：只影響排序，不刪除結果（§4.3）。 */
public record UserPreference(Region region, Period period) {

    public static final UserPreference NONE = new UserPreference(Region.ANY, Period.ANY);

    public UserPreference {
        if (region == null) region = Region.ANY;
        if (period == null) period = Period.ANY;
    }

    /** 有設定任一偏好（§5.1 的 Q4 條件）。 */
    public boolean isSet() {
        return region != Region.ANY || period != Period.ANY;
    }
}
