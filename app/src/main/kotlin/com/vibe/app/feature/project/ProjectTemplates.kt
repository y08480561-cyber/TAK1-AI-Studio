package com.vibe.app.feature.project

object ProjectTemplates {

    fun generateFiles(
        appName: String,
        packageName: String,
        templateId: String,
        accentHex: String
    ): Map<String, String> {
        val pkgPath = packageName.replace('.', '/')
        val safeName = appName.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val files = linkedMapOf<String, String>()

        files["src/main/AndroidManifest.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="$packageName">

                <application
                    android:name=".CrashHandlerApp"
                    android:allowBackup="true"
                    android:icon="@mipmap/ic_launcher"
                    android:label="@string/app_name"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.App">

                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent()

        files["src/main/res/values/colors.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <color name="color_primary">$accentHex</color>
                <color name="color_primary_dark">#312E81</color>
                <color name="color_background">#F8FAFC</color>
                <color name="color_surface">#FFFFFF</color>
                <color name="color_text_primary">#0F172A</color>
                <color name="color_text_secondary">#475569</color>
            </resources>
        """.trimIndent()

        files["src/main/res/values/strings.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">$safeName</string>
                <string name="welcome_subtitle">Built with VibeApp on-device studio</string>
            </resources>
        """.trimIndent()

        files["src/main/res/values/themes.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <style name="Theme.App" parent="Theme.MaterialComponents.DayNight.NoActionBar">
                    <item name="colorPrimary">@color/color_primary</item>
                    <item name="colorPrimaryDark">@color/color_primary_dark</item>
                    <item name="android:windowBackground">@color/color_background</item>
                </style>
            </resources>
        """.trimIndent()

        files["src/main/res/drawable/ic_launcher_background.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <shape xmlns:android="http://schemas.android.com/apk/res/android"
                android:shape="rectangle">
                <solid android:color="$accentHex" />
            </shape>
        """.trimIndent()

        files["src/main/res/drawable/ic_launcher_foreground.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <vector xmlns:android="http://schemas.android.com/apk/res/android"
                android:width="108dp"
                android:height="108dp"
                android:viewportWidth="108"
                android:viewportHeight="108">
                <path
                    android:fillColor="#FFFFFF"
                    android:pathData="M34,36 L54,74 L74,36 L64,36 L54,57 L44,36 Z" />
            </vector>
        """.trimIndent()

        files["src/main/java/$pkgPath/AppLogger.java"] = """
            package $packageName;

            import android.util.Log;

            public final class AppLogger {
                private static final String TAG = "VibeGeneratedApp";

                private AppLogger() {}

                public static void info(String message) {
                    Log.i(TAG, message);
                }

                public static void error(String message, Throwable throwable) {
                    Log.e(TAG, message, throwable);
                }
            }
        """.trimIndent()

        files["src/main/java/$pkgPath/CrashHandlerApp.java"] = """
            package $packageName;

            import android.app.Application;

            public class CrashHandlerApp extends Application {
                @Override
                public void onCreate() {
                    super.onCreate();
                    Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                        AppLogger.error("Uncaught crash on thread " + thread.getName(), error);
                    });
                }
            }
        """.trimIndent()

        when (templateId) {
            "counter_app" -> {
                files["src/main/res/layout/activity_main.xml"] = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:orientation="vertical"
                        android:gravity="center"
                        android:padding="24dp"
                        android:background="@color/color_background">

                        <TextView
                            android:id="@+id/tv_title"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="@string/app_name"
                            android:textSize="24sp"
                            android:textStyle="bold"
                            android:textColor="@color/color_text_primary" />

                        <TextView
                            android:id="@+id/tv_count"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="24dp"
                            android:layout_marginBottom="24dp"
                            android:text="0"
                            android:textSize="56sp"
                            android:textStyle="bold"
                            android:textColor="@color/color_primary" />

                        <LinearLayout
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:orientation="horizontal">

                            <Button
                                android:id="@+id/btn_decrement"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="-1" />

                            <Button
                                android:id="@+id/btn_reset"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:layout_marginStart="12dp"
                                android:layout_marginEnd="12dp"
                                android:text="Reset" />

                            <Button
                                android:id="@+id/btn_increment"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="+1" />
                        </LinearLayout>
                    </LinearLayout>
                """.trimIndent()

                files["src/main/java/$pkgPath/MainActivity.java"] = """
                    package $packageName;

                    import android.os.Bundle;
                    import android.widget.Button;
                    import android.widget.TextView;
                    import androidx.appcompat.app.AppCompatActivity;

                    public class MainActivity extends AppCompatActivity {
                        private int count = 0;

                        @Override
                        protected void onCreate(Bundle savedInstanceState) {
                            super.onCreate(savedInstanceState);
                            setContentView(R.layout.activity_main);

                            TextView tvCount = findViewById(R.id.tv_count);
                            Button btnIncrement = findViewById(R.id.btn_increment);
                            Button btnDecrement = findViewById(R.id.btn_decrement);
                            Button btnReset = findViewById(R.id.btn_reset);

                            btnIncrement.setOnClickListener(v -> {
                                count++;
                                tvCount.setText(String.valueOf(count));
                            });
                            btnDecrement.setOnClickListener(v -> {
                                count--;
                                tvCount.setText(String.valueOf(count));
                            });
                            btnReset.setOnClickListener(v -> {
                                count = 0;
                                tvCount.setText("0");
                            });
                        }
                    }
                """.trimIndent()
            }

            "notes_list" -> {
                files["src/main/res/layout/activity_main.xml"] = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:orientation="vertical"
                        android:padding="20dp"
                        android:background="@color/color_background">

                        <TextView
                            android:id="@+id/tv_header"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="@string/app_name"
                            android:textSize="24sp"
                            android:textStyle="bold"
                            android:textColor="@color/color_text_primary" />

                        <EditText
                            android:id="@+id/et_note"
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="16dp"
                            android:hint="Write a quick note..." />

                        <Button
                            android:id="@+id/btn_add_note"
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="10dp"
                            android:text="Save Note" />

                        <ListView
                            android:id="@+id/lv_notes"
                            android:layout_width="match_parent"
                            android:layout_height="0dp"
                            android:layout_weight="1"
                            android:layout_marginTop="12dp" />
                    </LinearLayout>
                """.trimIndent()

                files["src/main/java/$pkgPath/MainActivity.java"] = """
                    package $packageName;

                    import android.os.Bundle;
                    import android.widget.ArrayAdapter;
                    import android.widget.Button;
                    import android.widget.EditText;
                    import android.widget.ListView;
                    import androidx.appcompat.app.AppCompatActivity;
                    import java.util.ArrayList;

                    public class MainActivity extends AppCompatActivity {
                        private final ArrayList<String> notes = new ArrayList<>();

                        @Override
                        protected void onCreate(Bundle savedInstanceState) {
                            super.onCreate(savedInstanceState);
                            setContentView(R.layout.activity_main);

                            EditText input = findViewById(R.id.et_note);
                            Button saveBtn = findViewById(R.id.btn_add_note);
                            ListView listView = findViewById(R.id.lv_notes);

                            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                                this,
                                android.R.layout.simple_list_item_1,
                                notes
                            );
                            listView.setAdapter(adapter);

                            saveBtn.setOnClickListener(v -> {
                                String text = input.getText().toString().trim();
                                if (!text.isEmpty()) {
                                    notes.add(0, text);
                                    adapter.notifyDataSetChanged();
                                    input.setText("");
                                }
                            });
                        }
                    }
                """.trimIndent()
            }

            "dashboard" -> {
                files["src/main/res/layout/activity_main.xml"] = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:orientation="vertical"
                        android:padding="20dp"
                        android:background="@color/color_background">

                        <TextView
                            android:id="@+id/tv_title"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="@string/app_name"
                            android:textSize="26sp"
                            android:textStyle="bold"
                            android:textColor="@color/color_text_primary" />

                        <TextView
                            android:id="@+id/tv_subtitle"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="4dp"
                            android:text="Daily overview"
                            android:textColor="@color/color_text_secondary" />

                        <LinearLayout
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="20dp"
                            android:orientation="horizontal">

                            <TextView
                                android:id="@+id/tv_stat_streak"
                                android:layout_width="0dp"
                                android:layout_height="wrap_content"
                                android:layout_weight="1"
                                android:padding="16dp"
                                android:background="@color/color_surface"
                                android:text="7 Day Streak"
                                android:textStyle="bold" />

                            <TextView
                                android:id="@+id/tv_stat_tasks"
                                android:layout_width="0dp"
                                android:layout_height="wrap_content"
                                android:layout_weight="1"
                                android:layout_marginStart="12dp"
                                android:padding="16dp"
                                android:background="@color/color_surface"
                                android:text="4 / 5 Done"
                                android:textStyle="bold" />
                        </LinearLayout>

                        <ProgressBar
                            android:id="@+id/pb_daily"
                            style="?android:attr/progressBarStyleHorizontal"
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="20dp"
                            android:max="100"
                            android:progress="80" />

                        <Button
                            android:id="@+id/btn_log_checkin"
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="20dp"
                            android:text="Complete Check-In" />
                    </LinearLayout>
                """.trimIndent()

                files["src/main/java/$pkgPath/MainActivity.java"] = """
                    package $packageName;

                    import android.os.Bundle;
                    import android.widget.Button;
                    import android.widget.ProgressBar;
                    import android.widget.TextView;
                    import androidx.appcompat.app.AppCompatActivity;

                    public class MainActivity extends AppCompatActivity {
                        private int completed = 4;

                        @Override
                        protected void onCreate(Bundle savedInstanceState) {
                            super.onCreate(savedInstanceState);
                            setContentView(R.layout.activity_main);

                            TextView tvTasks = findViewById(R.id.tv_stat_tasks);
                            ProgressBar progress = findViewById(R.id.pb_daily);
                            Button checkIn = findViewById(R.id.btn_log_checkin);

                            checkIn.setOnClickListener(v -> {
                                if (completed < 5) {
                                    completed++;
                                    tvTasks.setText(completed + " / 5 Done");
                                    progress.setProgress(completed * 20);
                                }
                            });
                        }
                    }
                """.trimIndent()
            }

            else -> {
                files["src/main/res/layout/activity_main.xml"] = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:orientation="vertical"
                        android:gravity="center"
                        android:padding="24dp"
                        android:background="@color/color_background">

                        <TextView
                            android:id="@+id/tv_title"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="@string/app_name"
                            android:textSize="28sp"
                            android:textStyle="bold"
                            android:textColor="@color/color_text_primary" />

                        <TextView
                            android:id="@+id/tv_subtitle"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="8dp"
                            android:text="@string/welcome_subtitle"
                            android:textSize="15sp"
                            android:textColor="@color/color_text_secondary" />

                        <Button
                            android:id="@+id/btn_action"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="24dp"
                            android:text="Get Started" />
                    </LinearLayout>
                """.trimIndent()

                files["src/main/java/$pkgPath/MainActivity.java"] = """
                    package $packageName;

                    import android.os.Bundle;
                    import android.widget.Button;
                    import android.widget.Toast;
                    import androidx.appcompat.app.AppCompatActivity;

                    public class MainActivity extends AppCompatActivity {
                        @Override
                        protected void onCreate(Bundle savedInstanceState) {
                            super.onCreate(savedInstanceState);
                            setContentView(R.layout.activity_main);

                            Button button = findViewById(R.id.btn_action);
                            button.setOnClickListener(v ->
                                Toast.makeText(this, "Hello from " + getString(R.string.app_name), Toast.LENGTH_SHORT).show()
                            );
                        }
                    }
                """.trimIndent()
            }
        }

        return files
    }
}
