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
