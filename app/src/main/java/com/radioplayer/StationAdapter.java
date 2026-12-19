package com.radioplayer;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.List;

/** 电台列表适配器：显示名称 + 语种/码率，高亮当前电台 */
public class StationAdapter extends BaseAdapter {
    private final Context ctx;
    private final List<Station> data;
    private int selected = -1;

    public StationAdapter(Context ctx, List<Station> data) {
        this.ctx = ctx;
        this.data = data;
    }

    public void setSelected(int pos) {
        this.selected = pos;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return data.size();
    }

    @Override
    public Object getItem(int pos) {
        return data.get(pos);
    }

    @Override
    public long getItemId(int pos) {
        return pos;
    }

    private static class Holder {
        TextView name;
        TextView info;
    }

    @Override
    public View getView(int pos, View convertView, ViewGroup parent) {
        View v = convertView;
        Holder h;
        if (v == null) {
            v = LayoutInflater.from(ctx).inflate(R.layout.item_station, parent, false);
            h = new Holder();
            h.name = v.findViewById(R.id.tv_name);
            h.info = v.findViewById(R.id.tv_info);
            v.setTag(h);
        } else {
            h = (Holder) v.getTag();
        }
        Station s = data.get(pos);
        h.name.setText(s.name);
        h.info.setText(s.getInfo());
        h.name.setTextColor(pos == selected ? 0xFF1565C0 : 0xFF222222);
        return v;
    }
}
