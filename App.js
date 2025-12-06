import { useState } from 'react';
import { StyleSheet, SafeAreaView, KeyboardAvoidingView, Platform } from 'react-native';
import { StatusBar } from 'expo-status-bar';
import { MarkdownTextInput, parseExpensiMark } from '@expensify/react-native-live-markdown';

export default function App() {
  const [text, setText] = useState('# Welcome to Markdown Editor\n\nStart typing to see **live markdown** rendering!\n\n- Use bullets\n- Add `code`\n- Create **bold** and *italic* text');

  const onChangeText = (text) => {
    console.log(`Text length: ${text.length}`);
    setText(text);
  };


  return (
    <SafeAreaView style={styles.container}>
      <StatusBar style="auto" />
      <KeyboardAvoidingView
        behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
        style={styles.keyboardAvoid}
      >
        <MarkdownTextInput
          value={text}
          onChangeText={onChangeText}
          style={styles.editor}
          multiline
          autoFocus
          placeholder="Start typing..."
          parser={parseExpensiMark}
        />
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: '#fff',
  },
  keyboardAvoid: {
    flex: 1,
  },
  editor: {
    flex: 1,
    padding: 16,
    fontSize: 16,
    textAlignVertical: 'top',
  },
});
