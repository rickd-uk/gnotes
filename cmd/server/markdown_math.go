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

type inlineDisplayMathParser struct{}

func (inlineDisplayMathParser) Trigger() []byte { return []byte{'\\'} }

func (inlineDisplayMathParser) Parse(_ ast.Node, reader text.Reader, _ parser.Context) ast.Node {
	line, _ := reader.PeekLine()
	formula, opened := bytes.CutPrefix(line, []byte(`\[`))
	if !opened {
		return nil
	}
	source, _, closed := bytes.Cut(formula, []byte(`\]`))
	if !closed || len(bytes.TrimSpace(source)) == 0 || bytes.Contains(source, []byte(`\[`)) {
		return nil
	}
	reader.Advance(len(source) + 4)
	return &inlineDisplayMath{source: strings.TrimSpace(string(source))}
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
	formula, found := strings.CutPrefix(strings.TrimSpace(string(line)), `\[`)
	if !found {
		return nil, parser.NoChildren
	}
	if formula != "" {
		if source, rest, closed := strings.Cut(formula, `\]`); closed && rest == "" && strings.TrimSpace(source) != "" {
			return &displayMath{source: strings.TrimSpace(source), endLine: segment.Start}, parser.NoChildren
		}
		return nil, parser.NoChildren
	}
	source := reader.Source()
	for offset := segment.Stop; offset < len(source); {
		line, _, _ := bytes.Cut(source[offset:], []byte{'\n'})
		delimiter := bytes.TrimSpace(line)
		switch {
		case bytes.Equal(delimiter, []byte(`\]`)):
			if formula := strings.TrimSpace(string(source[segment.Stop:offset])); formula != "" {
				return &displayMath{source: formula, endLine: offset}, parser.NoChildren
			}
			return nil, parser.NoChildren
		case bytes.HasPrefix(delimiter, []byte(`\[`)):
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
