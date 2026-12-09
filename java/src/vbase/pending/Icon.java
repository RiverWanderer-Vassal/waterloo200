// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;

/**
 * The Vassal Plus icon (art/vassal-plus) for the helper's menu bar mark, at 18 and 36 pixels (1x and 2x Retina),
 * scaled from art/vassal-plus/png/vassal-plus-256.png with a Lanczos filter. Kept in the class, not as a resource
 * file, so the helper's jar is the package's classes alone ({@link Install#CLASSES}) however a core copies it.
 */
final class Icon {
  private Icon() { }

  static final String P18 = ""
    + "iVBORw0KGgoAAAANSUhEUgAAABIAAAASCAYAAABWzo5XAAAECElEQVR42nVUW2xUZRD+5j9nL90bgdZty6XcWmoXKAUKSAglJWoJ"
    + "DyhGNIJimlCDTyoxMSbGpfJkgg94iRr10ZfWW4MXiIlQJbQChlpJiL1ISwnd3XYvnLPn7Dlnz/nHh7YRE52HefgmM/lmvpkB/sOY"
    + "IfgCVAA0DxEA8DTCPIp2voJ3TjyDBwEgmYQAMOcAgJNzyZyEIIKkdrgA+NrHW33c0yN4QN1h3KYbMPHT+UHsm5iBt1Dkf43H0KD9"
    + "jK6dzYjfj2cGsL88CH54G47Ps1EXYirzPP0UVmIG+yDxBGzsGfydChFw3+H2NW+0xGu2p7Ku8/3nBf+R50bQsByRXVf/zUYlArtX"
    + "0Jl38W7VYkRQBBAAMjlcvjQRW/XlrpZTiWgcmZiN6KK7kDyCvI3gh4BM3jcaAQDpFM5+0RfYCBcfQSEJi9yONn78RHv1jzW8SI6l"
    + "U246m/Oy9zRXSoCN0DEA0ZMn4S0IIQDQsgM0++LbtvbyB/jBsthxDChV1UDH3lRsZHpWeI6jGmZJsSxHtRjeRv+SlY811nYTgXsO"
    + "zauWTDIBHDn4wuvXU0t+6Ts3fsTn9zOVNQVbduqcDd+AlndgmAZKVgl+FbBdG67raACod6G17m6S2zo6Xl3R+HRdLBTzvvmzU0kb"
    + "NYArEQ4L2v7oJG4VMnBKNkq2LU2dlEvZ3F/fjWffI4B7eyEBQKlL1CSatnZ9JvxLfUbhjkjnA6RZQbTVX4ZdFKhbKzE0amN2yAfT"
    + "LeJb8wxVr0+KNQ2dXQXjgeLmjaeGfL4tPrEk3nAstCgRLWQzXDQ8Utw0vr62Dden1sGveuCywMEnC5jalMdUY4TUUBPadrdEV9TV"
    + "1xq6tru/v90dG3vJVlSlMK5WLD0qfMuChp5n2y7hnlbGeLqKDmy5BpISd3KrMJjrAlfuAbur4XhxnslkYVuG0rTpeH0wsqNe0fJ2"
    + "zh/SKRBrfqRUImmWHEHSpt9GA9xYfZM2NBVwfuAhjOifIKg2w6NKZHM2MfuodnlzvKa2fudMamy/iiSLkW46Q/6+55VAQ6Ntaa5t"
    + "Q1QG74pbvJ1leZIElyHZgcdlWCUXetFFMAgQHCkrhMtcJppbKOJolCujVagEg/Qi5PoNobbWPU99+mzrgESeRdf7byKgFrF2XSs8"
    + "1MEnpjE++isYKjQtCxUAA0y6TlldRxYAiAiDF81RNXL18NGt5b2R8ISzefVbyvBEBLa9jsKxgOdYpEzd/uOCYaZOR4Jh38L1MsC0"
    + "sO5tbSwuXmRveaP/ldM9q4Zs2eIvk4nFcQ2FwjSAm8I0TQQC4fT0ZO85DfjnDcwVAwNAfz8knSSBEQxfqci8VlWpt1qG5Tlljwzt"
    + "q5BXrqtQfarCMIeBQ0oikVD+Bm687lz+fTGzAAAAAElFTkSuQmCC";

  static final String P36 = ""
    + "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";

  /** The icon at 18 (scale 1) or 36 (scale 2) pixels; null if it cannot be read. */
  static BufferedImage vassalPlus(int scale) {
    try {
      return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(scale >= 2 ? P36 : P18)));
    } catch (IOException | RuntimeException x) {
      return null;
    }
  }
}
