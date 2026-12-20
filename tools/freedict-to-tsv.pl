#!/usr/bin/env perl
# FreeDict TEI sözlüğünü ECReader'ın kullandığı TSV biçimine çevirir.
# Kullanım:
#   curl -LO https://download.freedict.org/dictionaries/eng-tur/0.3/freedict-eng-tur-0.3.src.tar.xz
#   tar -xJf freedict-eng-tur-0.3.src.tar.xz
#   perl tools/freedict-to-tsv.pl eng-tur/eng-tur.tei > app/src/main/assets/dict/eng-tur.tsv
# Çıktı: her satırda "madde<TAB>anlam1 | anlam2 ...", maddeler küçük harfe göre sıralı.
# SPDX-License-Identifier: GPL-3.0-or-later
use strict; use warnings;
binmode STDOUT, ':encoding(UTF-8)';
open my $in, '<:encoding(UTF-8)', $ARGV[0] or die "kullanım: $0 sozluk.tei\n";
local $/ = '</entry>';
my (%h, %disp);
sub unesc { my $s = shift; $s =~ s/\s+/ /g; $s =~ s/^\s+|\s+$//g;
  $s =~ s/&lt;/</g; $s =~ s/&gt;/>/g; $s =~ s/&quot;/"/g; $s =~ s/&apos;/'/g; $s =~ s/&amp;/&/g; $s }
while (my $e = <$in>) {
  next unless $e =~ /<entry>/;
  my ($orth) = $e =~ /<orth>(.*?)<\/orth>/s or next;
  my @senses;
  while ($e =~ /<sense[^>]*>(.*?)<\/sense>/sg) {
    my @q = grep { length } map { unesc($_) } ($1 =~ /<quote>(.*?)<\/quote>/sg);
    push @senses, join(', ', @q) if @q;
  }
  next unless @senses;
  $orth = unesc($orth);
  my $k = lc $orth;
  push @{ $h{$k} }, @senses;
  $disp{$k} //= $orth;
}
for my $k (sort keys %h) {
  my %seen; my @u = grep { !$seen{$_}++ } @{ $h{$k} };
  print "$disp{$k}\t", join(' | ', @u), "\n";
}
