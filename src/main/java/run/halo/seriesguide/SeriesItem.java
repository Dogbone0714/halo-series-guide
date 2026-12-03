package run.halo.seriesguide;

import java.time.Instant;

/**
 * 系列中的一集。
 *
 * @param name        文章的 metadata.name
 * @param title       文章標題
 * @param permalink   文章連結
 * @param order       metadata 設定的集數（可能為 null）
 * @param episode     排序後實際的第幾集（從 1 開始）
 * @param publishTime 發佈時間
 */
public record SeriesItem(String name, String title, String permalink, Double order, int episode,
                         Instant publishTime) {

    SeriesItem withEpisode(int episode) {
        return new SeriesItem(name, title, permalink, order, episode, publishTime);
    }
}
