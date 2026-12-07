package com.hypernova.launcher.ui

// An add the launcher was part way through when it was closed or recreated:
// a widget waiting on the system's allow screen or its own setup screen, or
// a shortcut waiting on an app's shortcut screen (#107).
//
// A screen opened for an answer gives that answer before the launcher is
// back in front (results come ahead of onResume). So when the launcher comes
// back holding an add, with nothing it opened still out to answer and the
// add not already being placed, the answer was lost: the process died, or
// the screen that would have answered went. The add is then finished or
// dropped on the user's word, once, instead of its widget id staying
// allocated with nothing on the home screen.
internal object InterruptedAdd {

    // What "Finish adding" does for a held widget.
    enum class Step {
        // Bound already: its setup screen again when it has one, else placed.
        SETUP_OR_PLACE,
        // Never bound (the allow screen's answer was lost): the add starts
        // over with a fresh id, and the held one is released.
        START_OVER,
        // Its app is gone: the id is released and nothing is placed.
        GONE
    }

    // held: an add is kept; answerOut: this screen opened the allow, setup or
    // shortcut screen and its answer has not come; placing: the answer came
    // and the item is waiting on the layout to load; prompting: the prompt is
    // already up.
    fun cutShort(held: Boolean, answerOut: Boolean, placing: Boolean, prompting: Boolean): Boolean =
        held && !answerOut && !placing && !prompting

    // Whether a "Finish adding" prompt closing drops the add: only on the
    // user's word (Back, a tap outside, a home press), not when it closes
    // with its screen (screenGoing: a recreate), as the add outlives that and
    // the next screen asks again. chosen: a button already settled it.
    fun discardsOnClose(chosen: Boolean, screenGoing: Boolean): Boolean = !chosen && !screenGoing

    fun step(bound: Boolean, providerInstalled: Boolean): Step = when {
        bound -> Step.SETUP_OR_PLACE
        providerInstalled -> Step.START_OVER
        else -> Step.GONE
    }
}
