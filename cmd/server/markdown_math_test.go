package main

import (
	"strings"
	"testing"
)

const exampleDisplayMath = `\[

E_{\min}=k_BT\ln 2

\]

\[

2.87\times10^{-21}\text{ J}

\]

Mathematically:
\[ (A,B,C)\rightarrow(A,B,C\oplus(A\land B)) \]`

func TestDisplayMathMarkdown(t *testing.T) {
	raw := exampleDisplayMath + "\n\n```text\n\\[ x^2 \\]\n```\n\n" +
		"\\[\n\n<em>literal</em> & x\n\n\\]\n\n\\[\n\n**ordinary Markdown**"
	got := mdToHTML(raw)
	if strings.Count(got, `class="display-math"`) != 4 {
		t.Fatalf("expected four display equations, got %s", got)
	}
	for _, want := range []string{
		`E_{\min}=k_BT\ln 2`,
		`2.87\times10^{-21}\text{ J}`,
		`(A,B,C)\rightarrow(A,B,C\oplus(A\land B))`,
		`<p>Mathematically:</p>`,
		`data-code-language="text"><code>`,
		`\[ x^2 \]`,
		`&lt;em&gt;literal&lt;/em&gt; &amp; x`,
		`<strong>ordinary Markdown</strong>`,
	} {
		if !strings.Contains(got, want) {
			t.Errorf("missing %q in %s", want, got)
		}
	}
}

const pastedDisplayMath = `This is known as Landauer's principle:\[E_{\min}=k_BT\ln 2\]At room temperature (300 K), the theoretical minimum energy dissipated when erasing one bit is approximately:\[2.87\times10^{-21}\text{ J}\]Mathematically:\[ (A,B,C)\rightarrow(A,B,C\oplus(A\land B)) \]The remarkable thing is that you can build a general-purpose computer entirely out of Toffoli gates.`

func TestPastedDisplayMathMarkdown(t *testing.T) {
	got := mdToHTML(pastedDisplayMath + "\n\n" + "`\\[x\\]`")
	if strings.Count(got, `<span class="display-math">`) != 3 ||
		!strings.Contains(got, `</span>At room temperature`) ||
		!strings.Contains(got, `</span>The remarkable thing`) ||
		!strings.Contains(got, `<code>\[x\]</code>`) {
		t.Fatalf("pasted equations or surrounding text changed: %s", got)
	}
}
