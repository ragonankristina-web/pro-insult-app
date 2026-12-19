package ru.brainy.assistant;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public class HomeWidget extends AppWidgetProvider {
    static final String TALK = "ru.brainy.assistant.TALK";
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Intent intent = new Intent(context, MainActivity.class).setAction(TALK);
        PendingIntent open = PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_IMMUTABLE);
        for (int id : ids) {
            RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.widget);
            view.setOnClickPendingIntent(R.id.talk, open);
            manager.updateAppWidget(id, view);
        }
    }
}
