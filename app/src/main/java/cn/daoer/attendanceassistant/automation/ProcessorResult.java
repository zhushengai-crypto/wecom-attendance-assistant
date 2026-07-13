package cn.daoer.attendanceassistant.automation;

public class ProcessorResult {
    public final boolean recognized;
    public final String message;

    public ProcessorResult(boolean recognized, String message) {
        this.recognized = recognized;
        this.message = message;
    }
}
