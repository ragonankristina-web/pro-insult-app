package ru.brainy.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

public class MicrophoneAccess extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){
            finish();
        }else if(state==null){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        boolean granted=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
        Toast.makeText(this,granted?"В чате нажмите «Диктовать»":"Включите микрофон в настройках Брэйни",Toast.LENGTH_LONG).show();
        finish();
    }
}
