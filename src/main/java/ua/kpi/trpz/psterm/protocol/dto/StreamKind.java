package ua.kpi.trpz.psterm.protocol.dto;

import com.google.gson.annotations.SerializedName;

/** Потік виводу: stdout, stderr або службове повідомлення терміналу. */
public enum StreamKind {
    @SerializedName("stdout") STDOUT,
    @SerializedName("stderr") STDERR,
    @SerializedName("info") INFO
}
