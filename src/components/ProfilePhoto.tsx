import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import { useState } from 'react';
import { Image, Modal, Pressable, Text, View } from 'react-native';
import { useAuth } from '../lib/Auth';
import { useProfilePhoto } from '../lib/profilePhoto';
import { useTheme } from '../theme/ThemeContext';
import { Button, Notice } from './ui';

export function ProfileAvatar({ size = 52, uri }: { size?: number; uri?: string | null }) {
  const photo = useProfilePhoto();
  const { profile } = useAuth();
  const { c } = useTheme();
  const source = uri === undefined ? photo.uri : uri;
  const label = (profile?.full_name ?? '').trim().split(/\s+/).slice(0, 2).map(p=>p[0]).join('').toUpperCase() || '?';
  return <View style={{ width:size,height:size,borderRadius:size/2,overflow:'hidden',alignItems:'center',justifyContent:'center',backgroundColor:c.blueSoft }}>
    {source ? <Image source={{uri:source}} accessibilityLabel="Фотография профиля" style={{width:size,height:size}} resizeMode="cover"/> :
      <Text style={{color:c.profileInk,fontSize:size*0.34,fontWeight:'700'}}>{label}</Text>}
  </View>;
}

export function ProfilePhotoEditor() {
  const { c } = useTheme();
  const photo = useProfilePhoto();
  const [open,setOpen]=useState(false);
  const [draft,setDraft]=useState<string|null>(null);
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const [notice,setNotice]=useState('');
  const show=()=>{setDraft(photo.uri);setError('');setNotice('');setOpen(true);};
  const choose=async()=>{
    setError('');setBusy(true);
    try {
      const result=await ImagePicker.launchImageLibraryAsync({mediaTypes:['images'],allowsEditing:true,aspect:[1,1],quality:0.8});
      if(result.canceled)return;
      const image=result.assets[0];
      if(!image || !image.width || !image.height)throw Error('Не удалось открыть изображение.');
      const side=Math.min(image.width,image.height);
      const context=ImageManipulator.manipulate(image.uri);
      context.crop({originX:Math.floor((image.width-side)/2),originY:Math.floor((image.height-side)/2),width:side,height:side}).resize({width:320,height:320});
      const rendered=await context.renderAsync();
      try {
        const compressed=await rendered.saveAsync({format:SaveFormat.JPEG,compress:0.8,base64:true});
        if(!compressed.base64)throw Error('Не удалось подготовить фотографию.');
        setDraft('data:image/jpeg;base64,'+compressed.base64);
      } finally { rendered.release(); context.release(); }
    }catch{setError('Не удалось открыть фотографию. Выберите изображение JPG или PNG и попробуйте ещё раз.');}
    finally{setBusy(false);}
  };
  const save=async()=>{
    setBusy(true);setError('');
    try{await photo.save(draft);setOpen(false);setNotice(draft?'Фотография сохранена на этом устройстве.':'Фотография удалена.');}
    catch{setError('Не удалось сохранить фотографию. Проверьте свободное место и попробуйте ещё раз.');}
    finally{setBusy(false);}
  };
  return <>
    <View style={{gap:10}}>
      <Pressable onPress={show} accessibilityRole="button" accessibilityLabel="Изменить фотографию профиля" style={{alignSelf:'flex-start'}}>
        <ProfileAvatar size={88}/>
      </Pressable>
      <Button title={photo.uri?'Изменить фотографию':'Добавить фотографию'} variant="soft" onPress={show}/>
      {notice?<Notice tone="ok">{notice}</Notice>:null}
    </View>
    <Modal visible={open} transparent animationType="fade" onRequestClose={()=>{if(!busy)setOpen(false);}}>
      <View style={{flex:1,backgroundColor:'#0009',padding:24,justifyContent:'center',alignItems:'center'}}>
        <View accessibilityViewIsModal style={{width:'100%',maxWidth:400,padding:22,borderRadius:24,backgroundColor:c.surface,gap:14}}>
          <Text accessibilityRole="header" style={{color:c.ink,fontSize:21,fontWeight:'700'}}>Фотография профиля</Text>
          <View style={{alignItems:'center'}}><ProfileAvatar size={168} uri={draft}/></View>
          <Text style={{color:c.inkSoft,textAlign:'center'}}>Фото будет показано в круглом аватаре.</Text>
          <Button title="Выбрать фотографию" variant="soft" disabled={busy} onPress={choose}/>
          {draft?<Button title="Удалить фотографию" variant="text" disabled={busy} onPress={()=>setDraft(null)}/>:null}
          {error?<Notice tone="error">{error}</Notice>:null}
          <Button title="Сохранить" loading={busy} onPress={save}/>
          <Button title="Отмена" variant="text" disabled={busy} onPress={()=>setOpen(false)}/>
        </View>
      </View>
    </Modal>
  </>;
}
