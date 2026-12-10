package ua.kpi.trpz.psterm.protocol;

import com.google.gson.annotations.SerializedName;

/** Вид повідомлення протоколу: запит, відповідь або подія сервера. */
public enum MessageKind {
    @SerializedName("request") REQUEST,
    @SerializedName("response") RESPONSE,
    @SerializedName("event") EVENT
}
