package org.swlab.etcetera.Util;

/** 특수무기 보관함, 압축, 분해 명령어 메시지에 쓰는 파스텔 색상. ColorManager.format 으로 변환해서 보낸다. */
public final class PastelColor {

    /** 명령어 안내 (청록) */
    public static final String COMMAND = "#9EE7E3";
    /** 성공 */
    public static final String OK = "#A8E6B8";
    /** 실패 */
    public static final String ERROR = "#FFA3A8";
    /** 주의 */
    public static final String NOTICE = "#FFE29A";

    public static final String PREFIX_SPECIAL_WEAPON = "#FFD3A8[특수무기] ";
    public static final String PREFIX_COMPRESS = "#A8D8FF[압축] ";
    public static final String PREFIX_DISASSEMBLE = "#C8B8FF[분해] ";

    private PastelColor() {
    }
}
