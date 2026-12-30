import { Button, SafeAreaView, ScrollView, Text, View, AppState, Alert } from 'react-native';
import ExpoNfc, { useNfcSession } from 'expo-nfc';
import { useEffect } from 'react';

export default function App() {

  const { isActive } = useNfcSession()

  console.log(isActive)

  const checkSupport = () => {
    console.log(ExpoNfc.isSupported())
    console.log(ExpoNfc.isEnabled())
  }

  const handleStartSession = async () => {
    console.log('Starting NFC session')
    try {
      await ExpoNfc.startSession()

      ExpoNfc.addListener('onTagDiscovered', (tag) => {
        console.log('Tag discovered:', tag)
      })
    } catch (error) {
      console.error(error)
    }
  }

  const handleStopSession = async () => {
    try {
      await ExpoNfc.stopSession()
    } catch (error) {
      console.error(error)
    }
  }

  const handleWrite = async () => {
    try {
      await ExpoNfc.writeNdef('Hello, NFC!')

      Alert.alert('Success', 'NFC tag written successfully')
    } catch (error) {
      console.error(error)
    }
  }

  const handleRead = async () => {
    try {
      const message = await ExpoNfc.readNdef()
      console.log(ExpoNfc.decodeTextRecord(message.records[0]))
    } catch (error) {
      console.error(error)
    }
  }

  return (
    <SafeAreaView style={styles.container}>
      <Text>Scanning: {isActive ? 'Yes' : 'No'}</Text>
      <ScrollView style={styles.container}>
        <Text style={styles.header}>Module API Example</Text>
        <Button title="Check NFC support" onPress={checkSupport} />
        <Button title="Start NFC session" onPress={handleStartSession} />
        <Button title="Stop NFC session" onPress={handleStopSession} />
        <Button title="Write NFC tag" onPress={handleWrite} />
        <Button title="Read NFC tag" onPress={handleRead} />
      </ScrollView>
    </SafeAreaView>
  );
}

function Group(props: { name: string; children: React.ReactNode }) {
  return (
    <View style={styles.group}>
      <Text style={styles.groupHeader}>{props.name}</Text>
      {props.children}
    </View>
  );
}

const styles = {
  header: { fontSize: 30, margin: 20 },
  groupHeader: { fontSize: 20, marginBottom: 20 },
  group: { margin: 20, backgroundColor: '#fff', borderRadius: 10, padding: 20 },
  container: { flex: 1, backgroundColor: '#eee' },
  view: { flex: 1, height: 200 },
};
