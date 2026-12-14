/**
 * Safe arithmetic evaluator (same grammar as the app's MathChecker). Used to check generated
 * calculations programmatically. No eval, no Function constructor.
 */
export function evaluate(expression: string): number {
  const s = expression.replace(/×/g, "*").replace(/÷/g, "/").replace(/−/g, "-").replace(/,/g, ".");
  let i = 0;
  const peek = () => {
    while (s[i] === " ") i++;
    return s[i];
  };
  const fail = (m: string): never => {
    throw new Error(m);
  };

  const expr = (): number => {
    let v = term();
    for (;;) {
      const c = peek();
      if (c === "+") { i++; v += term(); }
      else if (c === "-") { i++; v -= term(); }
      else return v;
    }
  };
  const term = (): number => {
    let v = unary();
    for (;;) {
      const c = peek();
      if (c === "*") { i++; v *= unary(); }
      else if (c === "/") {
        i++;
        const d = unary();
        if (d === 0) fail("division by zero");
        v /= d;
      } else return v;
    }
  };
  const unary = (): number => {
    const c = peek();
    if (c === "-") { i++; return -unary(); }
    if (c === "+") { i++; return unary(); }
    return power();
  };
  const power = (): number => {
    const base = atom();
    if (peek() === "^") { i++; return Math.pow(base, unary()); }
    return base;
  };
  const atom = (): number => {
    const c = peek();
    if (c === undefined) return fail("unexpected end");
    if (c === "(") {
      i++;
      const v = expr();
      if (peek() !== ")") fail("missing )");
      i++;
      return v;
    }
    const num = /^(\d+\.?\d*|\.\d+)([eE][-+]?\d+)?/.exec(s.slice(i));
    if (num) { i += num[0].length; return Number(num[0]); }
    const name = /^[a-zA-Z]+/.exec(s.slice(i));
    if (name) {
      i += name[0].length;
      const n = name[0].toLowerCase();
      if (n === "pi") return Math.PI;
      if (n === "e") return Math.E;
      if (peek() !== "(") fail(`unknown name ${n}`);
      i++;
      const a = expr();
      if (peek() !== ")") fail("missing )");
      i++;
      switch (n) {
        case "sqrt": return a < 0 ? fail("sqrt domain") : Math.sqrt(a);
        case "abs": return Math.abs(a);
        case "sin": return Math.sin(a);
        case "cos": return Math.cos(a);
        case "tan": return Math.tan(a);
        case "ln": return a <= 0 ? fail("ln domain") : Math.log(a);
        case "log": return a <= 0 ? fail("log domain") : Math.log10(a);
        case "exp": return Math.exp(a);
        default: return fail(`unknown function ${n}`);
      }
    }
    return fail(`unexpected ${c}`);
  };

  const v = expr();
  if (peek() !== undefined) fail(`unexpected ${s[i]}`);
  if (!Number.isFinite(v)) fail("not finite");
  return v;
}

export function evaluateOrNull(expression: string): number | null {
  try {
    return evaluate(expression);
  } catch {
    return null;
  }
}

export function closeEnough(a: number, b: number, relTol = 1e-3) {
  return Math.abs(a - b) <= Math.max(Math.abs(b) * relTol, 1e-9);
}
