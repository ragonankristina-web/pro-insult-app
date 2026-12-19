package ru.brainy.delivery;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

// Run with assertions enabled and a JVM org.json implementation. No network calls.
final class VerifyDelivery {
    static class Mock implements Api.Transport {
        int calls;
        String reply,method,raw,type;
        public JSONObject post(String endpoint,byte[] content,String mime)throws Exception {
            calls++;
            method=endpoint.substring(endpoint.lastIndexOf('/')+1);
            raw=new String(content,StandardCharsets.UTF_8);
            type=mime;
            if(reply==null)throw new IOException();
            return new JSONObject(reply);
        }
        String decoded()throws Exception{return URLDecoder.decode(raw,"UTF-8");}
    }
    interface Action { void run() throws Exception; }
    static void expect(Class<? extends Exception> type,Action action)throws Exception{
        try{action.run();throw new AssertionError("Unexpected success");}
        catch(Exception e){if(!type.isInstance(e))throw e;}
    }
    public static void main(String[] args)throws Exception{
        if(!VerifyDelivery.class.desiredAssertionStatus())throw new AssertionError("Use -ea");
        Mock m=new Mock();
        Api api=new Api("1:test",m);
        m.reply="{ok:true,result:{is_bot:true,username:'test'}}";
        assert api.verify(true).equals("@test");
        m.reply="{ok:true,result:{is_bot:false}}";
        expect(Api.Rejected.class,()->api.verify(true));
        m.reply="{ok:true,result:[{update_id:11,message:{chat:{type:'private',id:42,first_name:'Аня'},from:{id:42}}},"
                +"{update_id:12,message:{chat:{type:'group',id:-3}}},{update_id:13,message:{chat:{type:'private',id:42,first_name:'Анна'},from:{id:42}}}]}";
        java.util.List<Api.Peer> list=api.recent(true,10);
        assert list.size()==1 && list.get(0).name.equals("Анна") && api.nextOffset==14;
        assert m.method.equals("getUpdates")&&m.decoded().contains("offset=10");
        m.reply="{ok:true,result:{message_id:123,chat:{id:42}}}";
        assert api.send(true,42,"Я дома + чай & кофе",null,false,1)==123;
        assert m.method.equals("sendMessage")&&m.decoded().equals("chat_id=42&text=Я дома + чай & кофе");
        for(boolean video:new boolean[]{false,true}){
            assert api.send(true,42,null,new byte[]{65,66},video,1)==123;
            assert m.method.equals(video?"sendVideoNote":"sendVoice");
            assert m.type.startsWith("multipart/form-data; boundary=");
            assert m.raw.contains(video?"video_note":"voice")&&m.raw.contains(video?"brainy.mp4":"brainy.m4a");
            assert m.raw.contains("\r\n\r\nAB\r\n");
        }
        m.reply="{ok:true,result:{message_id:0,chat:{id:42}}}";
        expect(IOException.class,()->api.send(true,42,"тест",null,false,1));
        m.reply="{ok:true,result:{message_id:123,chat:{id:41}}}";
        expect(IOException.class,()->api.send(true,42,"тест",null,false,1));
        m.reply="{ok:false}";
        expect(Api.Rejected.class,()->api.send(true,42,"тест",null,false,1));
        m.reply="{response:{items:[{conversation:{peer:{id:42,type:'user'}}},{conversation:{peer:{id:7,type:'chat'}}}],profiles:[{id:42,first_name:'Анна',last_name:'А'}]}}";
        list=api.recent(false,0);
        assert list.size()==1 && list.get(0).name.equals("Анна А");
        m.reply="{response:34}";
        assert api.send(false,42,"тест",null,false,7)==34;
        assert m.method.equals("messages.send")&&m.decoded().contains("peer_id=42&random_id=7&message=тест");
        m.reply="{error:{}}";
        expect(Api.Rejected.class,()->api.send(false,42,"тест",null,false,7));
        m.reply="{response:0}";
        expect(IOException.class,()->api.send(false,42,"тест",null,false,7));
        int before=m.calls;
        expect(Api.Rejected.class,()->api.send(false,42,null,new byte[]{1},true,7));
        expect(Api.Rejected.class,()->api.send(true,0,"тест",null,false,1));
        assert before==m.calls;
        m.reply=null;
        expect(IOException.class,()->api.send(true,42,"тест",null,false,1));
        assert m.calls==before+1;
        System.out.println("OK Telegram / VK, media, recipients, receipts, errors and no retries");
    }
}
