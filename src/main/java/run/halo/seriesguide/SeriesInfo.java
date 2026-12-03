package run.halo.seriesguide;

import java.time.Instant;
import java.util.List;

/**
 * 一個系列的完整資料。
 *
 * @param name        系列名稱
 * @param total       總集數
 * @param latestTime  最新一集的發佈時間
 * @param items       依集數排序後的文章
 */
public record SeriesInfo(String name, int total, Instant latestTime, List<SeriesItem> items) {

    public int indexOf(String postName) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).name().equals(postName)) {
                return i;
            }
        }
        return -1;
    }
}
