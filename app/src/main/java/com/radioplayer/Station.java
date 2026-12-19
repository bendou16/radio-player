package com.radioplayer;

/** 对应服务端 /stations 返回的一条电台记录 */
public class Station {
    public String uuid = "";
    public String name = "";
    public String url = "";
    public String lang = "";
    public String codec = "";
    public int bitrate = 0;
    public String country = "";

    /** 列表副标题：语种 / 码率 / 编码 */
    public String getInfo() {
        StringBuilder sb = new StringBuilder();
        if (lang != null && !lang.isEmpty()) {
            sb.append(lang.toUpperCase()).append("  ");
        }
        if (bitrate > 0) {
            sb.append(bitrate).append(" kbps");
        }
        if (codec != null && !codec.isEmpty()) {
            if (sb.length() > 0) sb.append("  ");
            sb.append(codec);
        }
        return sb.toString().trim();
    }
}
