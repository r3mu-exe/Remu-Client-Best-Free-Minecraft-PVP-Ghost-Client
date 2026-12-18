package dev.renderbridge.feature.attack.quell.utils.strings;
public final class Concat { public static CharSequence sequences(CharSequence[] parts){return dev.renderbridge.util.CharSequences.concat(parts);} public static CharSequence formattedFloat(float value,int decimals){return String.format(java.util.Locale.ROOT,"%."+decimals+"f",value);} }
