// CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
package vmcore.vassalfix;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * VASSAL FIX, TO BE REMOVED with its package (see {@link VassalFix}): the module's name, not "java", when the player
 * points at the module in the Mac Dock (Mark, 2026-12-08: "on mac - why is the dock icon still mousing over as
 * "Java". I want it to give it's module name Waterloo 200").
 * <p>
 * Why it says "java": Vassal's Module Manager starts each module in a Player process of its own, a bare java program
 * outside any app bundle, and the Dock names such a process after its program file. Vassal's {@code -Xdock:name} sets
 * the application menu's name but not the Dock's. Mark's Vassal branch module-dock-name-wip fixes it at the start, by
 * starting the Player through a link named after the module.
 * <p>
 * What this does instead, from inside the running Player: it gives the process a new display name through macOS's
 * Launch Services, as Chromium does for its helper processes ({@code _LSSetApplicationInformationItem} with
 * {@code _kLSDisplayNameKey}). Those calls are not in Apple's public headers, and Java reaches them only through its
 * Foreign Function API ({@code java.lang.foreign}, Java 22 and later; Vassal 3.8 on a Mac runs on its own Java 26). The
 * module is compiled for Java 11, so every call goes through reflection. Java prints one warning about native access
 * the first time. Anything missing (an older Java, a macOS without the calls, Java refusing native access) leaves the
 * Dock as it was: it never throws and never stops the module.
 */
final class DockName {
  private DockName() { }

  static final String CORE_FOUNDATION = "/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation";
  static final String CORE_SERVICES = "/System/Library/Frameworks/CoreServices.framework/CoreServices";
  /** kCFStringEncodingUTF8 */
  static final int UTF8 = 0x08000100;
  /** kLSDefaultSessionID */
  static final int DEFAULT_SESSION = -2;

  /** What the last attempt did: "renamed", or why not (for the tests and the error log). */
  static String result = "not tried";

  /**
   * Names this process {@code name} in the Mac Dock. Does nothing on other systems.
   *
   * @return whether macOS accepted the new name
   */
  static boolean set(String name) {
    if (!VassalFix.isMac()) { result = "not a Mac"; return false; }
    if (name == null || name.trim().isEmpty()) { result = "no name"; return false; }
    try {
      final Ffi f = new Ffi();
      final Object cf = f.library(CORE_FOUNDATION), ls = f.library(CORE_SERVICES);
      final Object cname = f.handle(f.symbol(cf, "CFStringCreateWithCString"), f.address, f.address, f.address, f.integer)
        .invokeWithArguments(f.nul, f.cString(name.trim()), UTF8);
      final Object asn = f.handle(f.symbol(ls, "_LSGetCurrentApplicationASN"), f.address).invokeWithArguments();
      if (f.isNull(cname) || f.isNull(asn)) { result = "no name string or no application serial number"; return false; }
      final Object key = f.pointerAt(f.symbol(ls, "_kLSDisplayNameKey"));
      final Object status = f.handle(f.symbol(ls, "_LSSetApplicationInformationItem"), f.integer, f.integer, f.address, f.address, f.address, f.address)
        .invokeWithArguments(DEFAULT_SESSION, asn, key, cname, f.nul);
      result = Integer.valueOf(0).equals(status) ? "renamed" : "Launch Services refused it (" + status + ")";
      return "renamed".equals(result);
    }
    catch (Throwable t) {   // a decoration only: never stop a module over it
      result = "not available: " + t;
      return false;
    }
  }

  /**
   * The same plumbing on any system, for the tests: this process's id through C's {@code getpid}, or -1 where Java has
   * no Foreign Function API (before Java 22).
   */
  static long probe() {
    try {
      final Ffi f = new Ffi();
      final Object pid = f.handle(f.symbol(f.defaultLookup(), "getpid"), f.integer).invokeWithArguments();
      return ((Integer) pid).longValue();
    }
    catch (Throwable t) { result = "probe: " + t; return -1; }
  }

  /** Java's Foreign Function API through reflection (the module compiles for Java 11, which has no java.lang.foreign). */
  static final class Ffi {
    final Class<?> linkerC = Class.forName("java.lang.foreign.Linker");
    final Class<?> arenaC = Class.forName("java.lang.foreign.Arena");
    final Class<?> lookupC = Class.forName("java.lang.foreign.SymbolLookup");
    final Class<?> segC = Class.forName("java.lang.foreign.MemorySegment");
    final Class<?> fdC = Class.forName("java.lang.foreign.FunctionDescriptor");
    final Class<?> layoutC = Class.forName("java.lang.foreign.MemoryLayout");
    final Class<?> addrC = Class.forName("java.lang.foreign.AddressLayout");
    final Class<?> optC = Class.forName("java.lang.foreign.Linker$Option");
    final Class<?> valueC = Class.forName("java.lang.foreign.ValueLayout");
    final Object address = valueC.getField("ADDRESS").get(null);
    final Object integer = valueC.getField("JAVA_INT").get(null);
    final Object nul = segC.getField("NULL").get(null);
    final Object arena = arenaC.getMethod("global").invoke(null);
    final Object linker = linkerC.getMethod("nativeLinker").invoke(null);

    Ffi() throws ReflectiveOperationException { }

    Object library(String path) throws ReflectiveOperationException {
      return lookupC.getMethod("libraryLookup", String.class, arenaC).invoke(null, path, arena);
    }

    Object defaultLookup() throws ReflectiveOperationException {
      return linkerC.getMethod("defaultLookup").invoke(linker);
    }

    Object symbol(Object lookup, String name) throws ReflectiveOperationException {
      final Optional<?> o = (Optional<?>) lookupC.getMethod("find", String.class).invoke(lookup, name);
      if (!o.isPresent()) throw new NoSuchMethodException(name);
      return o.get();
    }

    /** A handle to call the C function at {@code at}, returning {@code result} and taking {@code args}. */
    MethodHandle handle(Object at, Object result, Object... args) throws ReflectiveOperationException {
      final Object layouts = Array.newInstance(layoutC, args.length);
      for (int i = 0; i < args.length; i++) Array.set(layouts, i, args[i]);
      final Method of = fdC.getMethod("of", layoutC, layouts.getClass());
      final Object fd = of.invoke(null, result, layouts);
      final Method dc = linkerC.getMethod("downcallHandle", segC, fdC, Array.newInstance(optC, 0).getClass());
      return (MethodHandle) dc.invoke(linker, at, fd, Array.newInstance(optC, 0));
    }

    /** A UTF-8, zero-ended copy of {@code s} that lives as long as the process. */
    Object cString(String s) throws ReflectiveOperationException {
      return arenaC.getMethod("allocateFrom", String.class).invoke(arena, s);
    }

    /** The pointer stored at {@code at} (a C global such as a CFStringRef constant). */
    Object pointerAt(Object at) throws ReflectiveOperationException {
      final Object wide = segC.getMethod("reinterpret", long.class).invoke(at, 8L);
      return segC.getMethod("get", addrC, long.class).invoke(wide, address, 0L);
    }

    boolean isNull(Object seg) throws ReflectiveOperationException {
      return seg == null || ((Long) segC.getMethod("address").invoke(seg)) == 0L;
    }
  }
}
