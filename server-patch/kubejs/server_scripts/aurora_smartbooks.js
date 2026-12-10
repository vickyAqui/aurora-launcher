// SmartBooks nao inclui receita propria (o autor ainda vai adicionar).
// Documento = capa de couro + paginas + livro e pena, para nao depender de criativo.
ServerEvents.recipes(event => {
    event.shaped('smartbooks:smart_book', [
        'PLP',
        'LBL',
        'PLP'
    ], {
        P: 'minecraft:paper',
        L: 'minecraft:leather',
        B: 'minecraft:writable_book'
    }).id('aurora:smart_book')
})
