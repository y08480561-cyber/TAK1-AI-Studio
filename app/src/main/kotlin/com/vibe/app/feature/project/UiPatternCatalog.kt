package com.vibe.app.feature.project

import com.vibe.app.data.model.UiPatternEntry

object UiPatternCatalog {
    val patterns: List<UiPatternEntry> = listOf(
        UiPatternEntry(
            id = "stat_card",
            category = "Block",
            title = "Stat Card",
            description = "Compact metric tile showing a bold KPI value and label",
            xmlSnippet = """
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="16dp"
                    android:background="@color/color_surface">
                    <TextView
                        android:id="@+id/tv_stat_label"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Active Projects"
                        android:textSize="12sp"
                        android:textColor="@color/color_text_secondary" />
                    <TextView
                        android:id="@+id/tv_stat_value"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="4dp"
                        android:text="12"
                        android:textSize="28sp"
                        android:textStyle="bold"
                        android:textColor="@color/color_text_primary" />
                </LinearLayout>
            """.trimIndent()
        ),
        UiPatternEntry(
            id = "info_card",
            category = "Block",
            title = "Info Card",
            description = "Two-line title and description container for tips or summaries",
            xmlSnippet = """
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="16dp"
                    android:background="@color/color_surface">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Quick Tip"
                        android:textStyle="bold"
                        android:textColor="@color/color_text_primary" />
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="4dp"
                        android:text="Tap any component to customize its properties."
                        android:textColor="@color/color_text_secondary" />
                </LinearLayout>
            """.trimIndent()
        ),
        UiPatternEntry(
            id = "form_text_field",
            category = "Block",
            title = "Form Text Field",
            description = "Labeled input row with hint text and spacing",
            xmlSnippet = """
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Title"
                        android:textSize="13sp"
                        android:textStyle="bold" />
                    <EditText
                        android:id="@+id/et_input"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="6dp"
                        android:hint="Enter value..." />
                </LinearLayout>
            """.trimIndent()
        ),
        UiPatternEntry(
            id = "bottom_action_bar",
            category = "Block",
            title = "Bottom Action Bar",
            description = "Horizontal button pair for Cancel and Save actions",
            xmlSnippet = """
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal"
                    android:padding="16dp">
                    <Button
                        android:id="@+id/btn_cancel"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="Cancel" />
                    <Button
                        android:id="@+id/btn_confirm"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:layout_marginStart="12dp"
                        android:text="Save" />
                </LinearLayout>
            """.trimIndent()
        ),
        UiPatternEntry(
            id = "empty_state",
            category = "Block",
            title = "Empty State",
            description = "Centered message inviting the user to create their first item",
            xmlSnippet = """
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="match_parent"
                    android:gravity="center"
                    android:orientation="vertical"
                    android:padding="32dp">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Nothing here yet"
                        android:textSize="18sp"
                        android:textStyle="bold" />
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="8dp"
                        android:text="Tap below to add your first item."
                        android:textColor="@color/color_text_secondary" />
                </LinearLayout>
            """.trimIndent()
        )
    )
}
