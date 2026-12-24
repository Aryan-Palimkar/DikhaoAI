// A captured Gemini response for these exact synthetic taps. Never substitute it for a live request.
export const recording = {
  "taps": [
    "Stopwatch",
    "Timer",
    "5",
    "00",
    "Start"
  ],
  "lesson": {
    "last_screen": "Timer, countdown running, 05:00",
    "pressed": [],
    "status": "ready",
    "goal": {
      "en": "Setting a five minute timer",
      "hi": "पाँच मिनट का टाइमर लगाना",
      "mr": "पाच मिनिटांचा टाइमर लावणे"
    },
    "question": {
      "en": "",
      "hi": "",
      "mr": ""
    },
    "steps": [
      {
        "events": [
          "E4"
        ],
        "say": {
          "en": "Tap the 'Timer' tab.",
          "hi": "'Timer' वाले बटन को दबाइए।",
          "mr": "'Timer' हे बटण दाबा।"
        },
        "why": {
          "en": "To open the timer screen.",
          "hi": "टाइमर स्क्रीन खोलने के लिए।",
          "mr": "टाइमर स्क्रीन उघडण्यासाठी."
        }
      },
      {
        "events": [
          "E6",
          "E8"
        ],
        "say": {
          "en": "Tap '5' and then '00' to set the time.",
          "hi": "समय सेट करने के लिए '5' और फिर '00' दबाइए।",
          "mr": "वेळ सेट करण्यासाठी '5' आणि मग '00' दाबा."
        },
        "why": {
          "en": "To select the duration.",
          "hi": "समय चुनने के लिए।",
          "mr": "वेळ निवडण्यासाठी."
        }
      },
      {
        "events": [
          "E10"
        ],
        "say": {
          "en": "Tap 'Start'.",
          "hi": "'Start' का बटन दबाइए।",
          "mr": "'Start' हे बटण दाबा."
        },
        "why": {
          "en": "To begin the countdown.",
          "hi": "उल्टी गिनती शुरू करने के लिए।",
          "mr": "वेळ मोजायला सुरुवात करण्यासाठी."
        }
      }
    ],
    "ignored": [
      {
        "events": [
          "E2"
        ],
        "reason": {
          "en": "The user corrected themselves.",
          "hi": "उपयोगकर्ता ने अपनी गलती सुधार ली।",
          "mr": "वापरकर्त्याने स्वतःची चूक सुधारली."
        }
      }
    ],
    "success": {
      "en": "The timer is now set and running.",
      "hi": "टाइमर अब शुरू हो गया है।",
      "mr": "टाइमर आता सुरू झाला आहे."
    },
    "model": "gemini-3.1-flash-lite",
    "ms": 3994
  }
}
