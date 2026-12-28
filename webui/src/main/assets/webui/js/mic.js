// The browser hands over the microphone only on a secure origin, so this reports
// the real state instead of assuming the permission was granted.
async function microphoneState(){
  if (!navigator.mediaDevices?.getUserMedia) return 'unsupported';
  try {
    const stream = await navigator.mediaDevices.getUserMedia({audio:true});
    stream.getTracks().forEach(track => track.stop());
    return 'granted';
  } catch (error) {
    return error.name;
  }
}

window.microphoneState = microphoneState;
