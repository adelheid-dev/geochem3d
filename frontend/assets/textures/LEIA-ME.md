# Texturas da Terra (opcional)

O globo procura aqui, antes de usar a CDN:

- `earth_day.jpg` — imagem diurna equiretangular (ex.: NASA Blue Marble, domínio público:
  https://visibleearth.nasa.gov/collection/1484/blue-marble)
- `earth_ocean.jpg` — máscara de água (branco = oceano, preto = terra), mesma projeção

Sem esses arquivos, o frontend usa as texturas do repositório do three.js via jsDelivr.
Com eles, o globo funciona offline e você pode usar resolução maior (8K, por exemplo).
