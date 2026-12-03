package run.halo.seriesguide;

/**
 * 外掛設定（對應 settings.yaml 的 basic 群組）。
 */
public class SeriesGuideConfig {

    public static final String GROUP = "basic";

    private boolean showTopToc = true;
    private boolean collapseToc = false;
    private boolean showBottomNav = true;
    private boolean enableProgress = true;
    private String overviewUrl = "";

    public boolean isShowTopToc() {
        return showTopToc;
    }

    public void setShowTopToc(boolean showTopToc) {
        this.showTopToc = showTopToc;
    }

    public boolean isCollapseToc() {
        return collapseToc;
    }

    public void setCollapseToc(boolean collapseToc) {
        this.collapseToc = collapseToc;
    }

    public boolean isShowBottomNav() {
        return showBottomNav;
    }

    public void setShowBottomNav(boolean showBottomNav) {
        this.showBottomNav = showBottomNav;
    }

    public boolean isEnableProgress() {
        return enableProgress;
    }

    public void setEnableProgress(boolean enableProgress) {
        this.enableProgress = enableProgress;
    }

    public String getOverviewUrl() {
        return overviewUrl;
    }

    public void setOverviewUrl(String overviewUrl) {
        this.overviewUrl = overviewUrl;
    }
}
