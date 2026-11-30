package app.exteraless.settings;

import android.annotation.SuppressLint;
import android.content.Context;

import org.telegram.ui.Components.SeekBarView;

import app.exteraless.appearance.AltSeekbar;

/** AltSeekbar for glyph rules: whole values, custom labels and a call when the finger lifts. */
@SuppressLint("ViewConstructor")
class GlyphSeekCell extends AltSeekbar {

    interface Formatter {
        String format(int value);
    }

    interface Listener {
        void onChange(int value);

        default void onRelease(int value) {
        }
    }

    private final Formatter formatter;

    GlyphSeekCell(Context context, int min, int max, String title, Formatter formatter,
                  Listener listener) {
        super(context, null, min, max, title, formatter.format(min), formatter.format(max));
        this.formatter = formatter;
        // AltSeekbar has no release callback, and the glyphs flash on release.
        seekBarView.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override
            public void onSeekBarDrag(boolean stop, float progress) {
                int value = Math.round(GlyphSeekCell.this.min
                        + (GlyphSeekCell.this.max - GlyphSeekCell.this.min) * progress);
                if (value != roundedValue) {
                    updateHeader(value);
                    listener.onChange(value);
                }
                if (stop) {
                    listener.onRelease(value);
                }
            }
        });
    }

    @Override
    public CharSequence getTextForHeader() {
        // The super constructor asks for the text before the formatter is set.
        if (formatter == null) {
            return super.getTextForHeader();
        }
        return formatter.format(roundedValue);
    }
}
