import { Button, SafeAreaView, ScrollView, Text, View } from 'react-native';
import ExpoNfc from 'expo-nfc';
import { useEffect } from 'react';

export default function App() {
  const checkSupport = () => {
    console.log(ExpoNfc.isSupported())
    console.log(ExpoNfc.isEnabled())
  }

  useEffect(() => {
    const startedSubscription = ExpoNfc.addListener('onSessionStarted', () => {
      console.log('Session started')
    })

    const stoppedSubscription = ExpoNfc.addListener('onSessionStopped', () => {
      console.log('Session stopped')
    })

    ExpoNfc.startSession()

    const subscription = ExpoNfc.addListener('onTagDiscovered', (tag) => {
      console.log(tag)
    })

    return () => {
      ExpoNfc.stopSession()
      subscription.remove()
      startedSubscription.remove()
      stoppedSubscription.remove()
    }
  }, [])

  const handleWrite = async () => {
    try {
      await ExpoNfc.writeNdef('Hello, NFC!')
    } catch (error) {
      console.error(error)
    }
  }

  return (
    <SafeAreaView style={styles.container}>
      <ScrollView style={styles.container}>
        <Text style={styles.header}>Module API Example</Text>
        <Button title="Check NFC support" onPress={checkSupport} />
        <Button title="Write NFC tag" onPress={handleWrite} />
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
