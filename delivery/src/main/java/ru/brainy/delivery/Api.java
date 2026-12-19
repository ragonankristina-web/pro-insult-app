package ru.brainy.delivery;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

final class Api {
    static final class Rejected extends Exception {
        Rejected(String error){super(error);}
    }
    interface Transport {
        JSONObject post(String endpoint,byte[] body,String type)throws Exception;
    }
    static JSONObject https(String endpoint,byte[] body,String type)throws Exception{
        HttpsURLConnection link=(HttpsURLConnection)new URL(endpoint).openConnection();
        try{
            link.setInstanceFollowRedirects(false);
            link.setConnectTimeout(12000);
            link.setReadTimeout(45000);
            link.setRequestMethod("POST");
            link.setDoOutput(true);
            link.setFixedLengthStreamingMode(body.length);
            link.setRequestProperty("Content-Type",type);
            try(OutputStream stream=link.getOutputStream()){stream.write(body);}
            int status=link.getResponseCode();
            if(status>=400 && status<500)throw new Rejected("Сервис отклонил запрос. Проверьте подключение, адресата и права.");
            if(status!=200)throw new IOException();
            try(InputStream in=link.getInputStream()){
                return new JSONObject(new String(read(in,6_000_000),StandardCharsets.UTF_8));
            }
        }finally{link.disconnect();}
    }
    static byte[] read(InputStream input,int limit)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buf=new byte[32768];
        int n;
        while((n=input.read(buf))!=-1){
            if(data.size()+n>limit)throw new IOException();
            data.write(buf,0,n);
        }
        return data.toByteArray();
    }
    private final String token;
    private final Transport transport;
    Api(String token,Transport transport){this.token=token;this.transport=transport;}
    private static String encode(String value)throws Exception{return URLEncoder.encode(value,"UTF-8");}
    private JSONObject form(String url,String... args)throws Exception{
        StringJoiner body=new StringJoiner("&");
        for(int i=0;i<args.length;i+=2)body.add(args[i]+"="+encode(args[i+1]));
        return transport.post(url,body.toString().getBytes(StandardCharsets.UTF_8),"application/x-www-form-urlencoded; charset=UTF-8");
    }
    private String tg(String method)throws Rejected{
        if(!token.matches("[0-9]+:[A-Za-z0-9_-]+"))throw new Rejected("Проверьте токен Telegram.");
        return "https://api.telegram.org/bot"+token+"/"+method;
    }
    private Object telegramResult(JSONObject response)throws Exception{
        if(!response.getBoolean("ok"))throw new Rejected("Telegram отклонил запрос.");
        return response.get("result");
    }
    private Object vk(String method,String... fields)throws Exception{
        String[] params=Arrays.copyOf(fields,fields.length+4);
        params[fields.length]="access_token";params[fields.length+1]=token;
        params[fields.length+2]="v";params[fields.length+3]="5.199";
        JSONObject reply=form("https://api.vk.com/method/"+method,params);
        if(reply.has("error"))throw new Rejected("ВК отклонил запрос. Проверьте ключ сообщества и доступ к сообщениям.");
        return reply.get("response");
    }
    String verify(boolean telegram)throws Exception{
        if(telegram){
            JSONObject bot=(JSONObject)telegramResult(form(tg("getMe")));
            if(!bot.getBoolean("is_bot"))throw new Rejected("Нужен токен бота.");
            return "@"+bot.getString("username");
        }
        vk("groups.getTokenPermissions");
        vk("messages.getConversations","count","1");
        return "Сообщество ВК";
    }
    static final class Peer {
        final long id;
        final String name;
        Peer(long id,String name){this.id=id;this.name=name;}
        String label(){return name+" · "+id;}
    }
    long nextOffset;
    List<Peer> recent(boolean telegram,long offset)throws Exception{
        Map<Long,Peer> peers=new LinkedHashMap<>();
        nextOffset=offset;
        if(telegram){
            JSONArray updates=(JSONArray)telegramResult(form(tg("getUpdates"),"limit","100","timeout","0","offset",Long.toString(offset),
                "allowed_updates","[\"message\"]"));
            for(int i=updates.length()-1;i>=0;i--){
                JSONObject update=updates.getJSONObject(i);
                nextOffset=Math.max(nextOffset,update.getLong("update_id")+1);
                JSONObject msg=update.optJSONObject("message");
                if(msg==null)continue;
                JSONObject chat=msg.getJSONObject("chat");
                long id=chat.getLong("id");
                if(id<=0||!"private".equals(chat.getString("type"))||msg.getJSONObject("from").getLong("id")!=id)continue;
                String name=chat.optString("first_name","")+" "+chat.optString("last_name","");
                if(chat.has("username"))name+=" @"+chat.getString("username");
                peers.putIfAbsent(id,new Peer(id,name.trim()));
            }
        }else{
            JSONObject response=(JSONObject)vk("messages.getConversations","count","100","extended","1");
            Map<Long,String> names=new HashMap<>();
            JSONArray profiles=response.optJSONArray("profiles");
            if(profiles!=null)for(int i=0;i<profiles.length();i++){
                JSONObject p=profiles.getJSONObject(i);
                names.put(p.getLong("id"),p.optString("first_name")+" "+p.optString("last_name"));
            }
            JSONArray items=response.getJSONArray("items");
            for(int i=0;i<items.length();i++){
                JSONObject peer=items.getJSONObject(i).getJSONObject("conversation").getJSONObject("peer");
                long id=peer.getLong("id");
                if(id>0&&"user".equals(peer.getString("type")))peers.put(id,new Peer(id,names.getOrDefault(id,"ВК")));
            }
        }
        return new ArrayList<>(peers.values());
    }
    long send(boolean telegram,long recipient,String text,byte[] file,boolean video,int randomId)throws Exception{
        if(recipient<=0)throw new Rejected("Выберите получателя.");
        String id=Long.toString(recipient);
        if(!telegram){
            if(file!=null)throw new Rejected("Для файла выберите обычную отправку во ВКонтакте.");
            Object result=vk("messages.send","peer_id",id,"random_id",Integer.toString(randomId),"message",text);
            if(!(result instanceof Number)||((Number)result).longValue()<=0)throw new IOException();
            return ((Number)result).longValue();
        }
        JSONObject reply;
        if(file==null){
            reply=form(tg("sendMessage"),"chat_id",id,"text",text);
        }else{
            String boundary="brainy"+UUID.randomUUID();
            String field=video?"video_note":"voice";
            String header="--"+boundary+"\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n"+id+"\r\n--"+boundary+
                "\r\nContent-Disposition: form-data; name=\""+field+"\"; filename=\"brainy."+(video?"mp4":"m4a")+
                "\"\r\nContent-Type: "+(video?"video/mp4":"audio/mp4")+"\r\n\r\n";
            ByteArrayOutputStream upload=new ByteArrayOutputStream();
            upload.write(header.getBytes(StandardCharsets.UTF_8));upload.write(file);
            upload.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
            reply=transport.post(tg(video?"sendVideoNote":"sendVoice"),upload.toByteArray(),"multipart/form-data; boundary="+boundary);
        }
        JSONObject message=(JSONObject)telegramResult(reply);
        long messageId=message.getLong("message_id");
        if(messageId<=0||message.getJSONObject("chat").getLong("id")!=recipient)throw new IOException();
        return messageId;
    }
}
