import {CameraView,useCameraPermissions} from 'expo-camera';
import {Text,View} from 'react-native';
import {Button} from './ui';
export function QrScanner({found}:{found:(code:string)=>void}){const [permission,request]=useCameraPermissions();if(!permission?.granted)return <View><Text>Разрешите камеру, чтобы считать QR-код.</Text><Button title="Разрешить камеру" onPress={()=>{void request();}}/></View>;return <CameraView style={{height:230,borderRadius:18}} facing="back" barcodeScannerSettings={{barcodeTypes:['qr']}} onBarcodeScanned={r=>found(r.data)}/>;}
