import katex from 'katex';

function renderDisplayMath(root) {
  for (const block of root.querySelectorAll('.display-math')) {
    const source = block.textContent;
    try {
      katex.render(source, block, {
        displayMode: true,
        output: 'mathml',
        trust: false,
        maxSize: 20,
      });
    } catch (error) {
      if (!(error instanceof katex.ParseError)) throw error;
      block.textContent = source;
    }
  }
}

window.GnotesMath = { renderDisplayMath };
