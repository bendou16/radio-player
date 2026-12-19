package com.radioplayer;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 主界面：启动时拉取 /stations，点电台交给前台服务播放 */
public class MainActivity extends Activity {
    private static final String TAG = "RadioPlayer";
    public static final String STATIONS_URL = "http://177.3.32.219/radio/stations";

    private final List<Station> stations = new ArrayList<>();
    private StationAdapter adapter;
    private TextView tvCount;
    private TextView tvNow;
    private Button btnPlay;

    private RadioService.RadioBinder binder;
    private boolean bound = false;
    private int selectedPos = -1;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            binder = (RadioService.RadioBinder) service;
            bound = true;
            updateControls();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            bound = false;
            binder = null;
        }
    };

    private final BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            updateControls();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvCount = findViewById(R.id.tv_count);
        tvNow = findViewById(R.id.tv_now);
        ListView list = findViewById(R.id.list);
        btnPlay = findViewById(R.id.btn_play);
        Button btnStop = findViewById(R.id.btn_stop);
        Button btnRefresh = findViewById(R.id.btn_refresh);

        adapter = new StationAdapter(this, stations);
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos >= stations.size()) return;
                Station s = stations.get(pos);
                selectedPos = pos;
                adapter.setSelected(pos);
                startAndBindService();
                if (bound && binder != null) {
                    binder.getService().play(s.url, s.name);
                    Toast.makeText(MainActivity.this, "正在播放：" + s.name,
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, "服务未就绪，请重试",
                            Toast.LENGTH_SHORT).show();
                }
                updateControls();
            }
        });

        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startAndBindService();
                if (bound && binder != null) {
                    RadioService svc = binder.getService();
                    if (svc.isPlaying()) {
                        svc.togglePlayPause();
                    } else if (svc.hasTrack()) {
                        svc.resume();
                    } else if (selectedPos >= 0 && selectedPos < stations.size()) {
                        Station s = stations.get(selectedPos);
                        svc.play(s.url, s.name);
                    } else {
                        Toast.makeText(MainActivity.this, "请先点选一个电台",
                                Toast.LENGTH_SHORT).show();
                    }
                }
                updateControls();
            }
        });

        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bound && binder != null) binder.getService().stopPlayback();
                updateControls();
            }
        });

        btnRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadStations();
            }
        });

        registerUpdateReceiver();
        // 仅绑定服务（不启动前台通知），点播放时才转前台
        bindOnly();
        loadStations();
    }

    private void registerUpdateReceiver() {
        IntentFilter filter = new IntentFilter(RadioService.ACTION_UPDATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(updateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(updateReceiver, filter);
        }
    }

    /** 只绑定，取得 Binder 但不开前台服务 */
    private void bindOnly() {
        Intent i = new Intent(this, RadioService.class);
        bindService(i, conn, Context.BIND_AUTO_CREATE);
    }

    /** 启动前台服务并绑定（点播放时调用） */
    private void startAndBindService() {
        Intent i = new Intent(this, RadioService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        bindService(i, conn, Context.BIND_AUTO_CREATE);
    }

    private void updateControls() {
        if (bound && binder != null) {
            RadioService svc = binder.getService();
            String name = svc.getCurrentName();
            tvNow.setText(name.isEmpty()
                    ? getString(R.string.no_station)
                    : getString(R.string.now_playing, name));
            btnPlay.setText(svc.isPlaying() ? R.string.pause : R.string.play);
        } else {
            tvNow.setText(R.string.no_station);
            btnPlay.setText(R.string.play);
        }
    }

    private void loadStations() {
        tvCount.setText(R.string.loading);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Station> result = fetchStations();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        stations.clear();
                        stations.addAll(result);
                        adapter.notifyDataSetChanged();
                        tvCount.setText(getString(R.string.station_count, result.size()));
                        if (result.isEmpty()) {
                            Toast.makeText(MainActivity.this, R.string.load_failed,
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private List<Station> fetchStations() {
        List<Station> list = new ArrayList<>();
        HttpURLConnection c = null;
        try {
            URL url = new URL(STATIONS_URL);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setRequestMethod("GET");
            if (c.getResponseCode() == HttpURLConnection.HTTP_OK) {
                String json = readAll(c.getInputStream());
                JSONObject root = new JSONObject(json);
                JSONArray arr = root.getJSONArray("stations");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Station s = new Station();
                    s.uuid = o.optString("uuid", "");
                    s.name = o.optString("name", "");
                    s.url = o.optString("url", "");
                    s.lang = o.optString("lang", "");
                    s.codec = o.optString("codec", "");
                    s.bitrate = o.optInt("bitrate", 0);
                    s.country = o.optString("country", "");
                    if (!s.url.isEmpty()) list.add(s);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "fetchStations failed", e);
        } finally {
            if (c != null) c.disconnect();
        }
        return list;
    }

    private String readAll(InputStream in) throws Exception {
        BufferedReader r =
                new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        return sb.toString();
    }

    @Override
    protected void onDestroy() {
        if (bound) unbindService(conn);
        unregisterReceiver(updateReceiver);
        super.onDestroy();
    }
}
