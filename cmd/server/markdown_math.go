package main

import (
	"bytes"
	"html"
	"strings"

	"github.com/yuin/goldmark/ast"
	"github.com/yuin/goldmark/parser"
	"github.com/yuin/goldmark/renderer"
	"github.com/yuin/goldmark/text"
	"github.com/yuin/goldmark/util"
)

var kindDisplayMath = ast.NewNodeKind("DisplayMath")

type displayMath struct {
	ast.BaseBlock
	source  string
	endLine int
}

func (*displayMath) Kind() ast.NodeKind { return kindDisplayMath }
func (*displayMath) IsRaw() bool        { return true }
func (n *displayMath) Dump(source []byte, level int) {
	ast.DumpHelper(n, source, level, map[string]string{"TeX": n.source}, nil)
}

type inlineDisplayMath struct {
	ast.BaseInline
	source string
}

var kindInlineDisplayMath = ast.NewNodeKind("InlineDisplayMath")

func (*inlineDisplayMath) Kind() ast.NodeKind { return kindInlineDisplayMath }
func (n *inlineDisplayMath) Dump(source []byte, level int) {
	ast.DumpHelper(n, source, level, map[string]string{"TeX": n.source}, nil)
}

// Ordinary Tiptap text nodes escape Markdown punctuation when serialized.
// Decode one layer only inside a pair of correspondingly escaped delimiters.
type mathDelimiters struct{ open, close string }

var texDelimiters = mathDelimiters{`\[`, `\]`}
var richTextDelimiters = mathDelimiters{`\\\[`, `\\\]`}

func mathOpening(line string) (string, mathDelimiters, bool) {
	for _, d := range []mathDelimiters{texDelimiters, richTextDelimiters} {
		if rest, ok := strings.CutPrefix(line, d.open); ok {
			return rest, d, true
		}
	}
	return "", mathDelimiters{}, false
}

func (d mathDelimiters) formula(source string) string {
	if d == richTextDelimiters {
		var out strings.Builder
		for i := 0; i < len(source); i++ {
			if source[i] == '\\' && i+1 < len(source) && strings.ContainsRune("\\\x60*_[]~", rune(source[i+1])) {
				i++
			}
			out.WriteByte(source[i])
		}
		source = html.UnescapeString(out.String())
	}
	return strings.TrimSpace(source)
}

type inlineDisplayMathParser struct{}

func (inlineDisplayMathParser) Trigger() []byte { return []byte{'\\'} }

func (inlineDisplayMathParser) Parse(_ ast.Node, reader text.Reader, _ parser.Context) ast.Node {
	line, _ := reader.PeekLine()
	formula, d, opened := mathOpening(string(line))
	if !opened {
		return nil
	}
	source, _, closed := strings.Cut(formula, d.close)
	if !closed || strings.TrimSpace(source) == "" || strings.Contains(source, d.open) {
		return nil
	}
	reader.Advance(len(source) + len(d.open) + len(d.close))
	return &inlineDisplayMath{source: d.formula(source)}
}

type displayMathParser struct{}

func (displayMathParser) Trigger() []byte                             { return []byte{'\\'} }
func (displayMathParser) CanInterruptParagraph() bool                 { return true }
func (displayMathParser) CanAcceptIndentedLine() bool                 { return false }
func (displayMathParser) Close(ast.Node, text.Reader, parser.Context) {}

func (displayMathParser) Open(parent ast.Node, reader text.Reader, _ parser.Context) (ast.Node, parser.State) {
	if parent.Kind() != ast.KindDocument {
		return nil, parser.NoChildren
	}
	line, segment := reader.PeekLine()
	formula, d, found := mathOpening(strings.TrimSpace(string(line)))
	if !found {
		return nil, parser.NoChildren
	}
	if formula != "" {
		if source, rest, closed := strings.Cut(formula, d.close); closed && rest == "" && strings.TrimSpace(source) != "" {
			return &displayMath{source: d.formula(source), endLine: segment.Start}, parser.NoChildren
		}
		return nil, parser.NoChildren
	}
	source := reader.Source()
	for offset := segment.Stop; offset < len(source); {
		line, _, _ := bytes.Cut(source[offset:], []byte{'\n'})
		delimiter := bytes.TrimSpace(line)
		switch {
		case bytes.Equal(delimiter, []byte(d.close)):
			if formula := d.formula(string(source[segment.Stop:offset])); formula != "" {
				return &displayMath{source: formula, endLine: offset}, parser.NoChildren
			}
			return nil, parser.NoChildren
		case bytes.HasPrefix(delimiter, []byte(d.open)):
			// A new opener leaves an earlier unmatched opener as ordinary Markdown.
			return nil, parser.NoChildren
		}
		offset += len(line) + 1
	}
	return nil, parser.NoChildren
}

func (displayMathParser) Continue(node ast.Node, reader text.Reader, _ parser.Context) parser.State {
	_, current := reader.PeekLine()
	end := node.(*displayMath).endLine
	if current.Start > end {
		return parser.Close
	}
	reader.AdvanceToEOL()
	if current.Start == end {
		return parser.Close
	}
	return parser.Continue | parser.NoChildren
}

type displayMathRenderer struct{}

func (displayMathRenderer) RegisterFuncs(reg renderer.NodeRendererFuncRegisterer) {
	reg.Register(kindInlineDisplayMath, func(w util.BufWriter, _ []byte, node ast.Node, entering bool) (ast.WalkStatus, error) {
		if !entering {
			return ast.WalkContinue, nil
		}
		source := html.EscapeString(node.(*inlineDisplayMath).source)
		_, err := w.WriteString(`<span class="display-math">` + strings.ReplaceAll(source, "[", "&#91;") + "</span>")
		return ast.WalkContinue, err
	})
	reg.Register(kindDisplayMath, func(w util.BufWriter, _ []byte, node ast.Node, entering bool) (ast.WalkStatus, error) {
		if !entering {
			return ast.WalkContinue, nil
		}
		source := html.EscapeString(node.(*displayMath).source)
		_, err := w.WriteString(`<div class="display-math">` + strings.ReplaceAll(source, "[", "&#91;") + "</div>\n")
		return ast.WalkContinue, err
	})
}
