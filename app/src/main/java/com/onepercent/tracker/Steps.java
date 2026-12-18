package com.onepercent.tracker;
import android.app.*;import android.content.*;import android.hardware.*;import android.os.*;import java.time.*;
public class Steps extends Service implements SensorEventListener {
 SensorManager manager; float last=-1; String day="";
 public int onStartCommand(Intent i,int f,int id){NotificationManager n=getSystemService(NotificationManager.class);n.createNotificationChannel(new NotificationChannel("steps","Live steps",NotificationManager.IMPORTANCE_LOW));startForeground(1,new Notification.Builder(this,"steps").setSmallIcon(android.R.drawable.ic_menu_directions).setContentTitle("1% • Live step tracking").setContentText("Counting steps while tracking is active").build()); if(manager==null){manager=getSystemService(SensorManager.class);Sensor s=manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);if(s==null){stopSelf();return START_NOT_STICKY;}manager.registerListener(this,s,SensorManager.SENSOR_DELAY_NORMAL);}return START_STICKY;}
 public void onSensorChanged(SensorEvent e){String d=LocalDate.now().toString();float v=e.values[0];android.content.SharedPreferences p=getSharedPreferences("life",0);if(last>=0&&v>=last&&d.equals(day)){int count=p.getInt(d+":steps",0)+(int)(v-last);p.edit().putInt(d+":steps",count).apply();}last=v;day=d;}
 public void onAccuracyChanged(Sensor s,int a){} public IBinder onBind(Intent i){return null;}public void onDestroy(){if(manager!=null)manager.unregisterListener(this);super.onDestroy();}
}
